#!/usr/bin/env python3
"""A fake Samsung Tizen TV for testing TVControl without a real TV.

It serves the parts of Samsung's remote API that TVControl uses:
  - REST on port 8001: GET /api/v2/ (device info), POST /api/v2/applications/<id> (launch)
  - a secure WebSocket on port 8002: /api/v2/channels/samsung.remote.control
  - SSDP replies for urn:samsung.com:device:RemoteControlReceiver:1, so it shows under Nearby TVs

Usage:
  python3 tools/fake_samsung_tv.py [--name "Fake Samsung"] [--deny] [--no-text-field] [--no-ssdp]

Run it on a computer on the same Wi-Fi as the phone, then pick it under Nearby TVs or use
Add by IP with the computer's address. The first connection asks you to allow it here, like the
pairing prompt on a real TV. Needs Python 3.9+ and the openssl command (for the TLS certificate).
"""
import argparse
import base64
import hashlib
import json
import os
import secrets
import socket
import ssl
import struct
import subprocess
import sys
import tempfile
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

SEARCH_TARGET = "urn:samsung.com:device:RemoteControlReceiver:1"
WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
APPS = [
    {"appId": "fake.youtube", "app_type": 2, "name": "YouTube"},
    {"appId": "fake.netflix", "app_type": 2, "name": "Netflix"},
    {"appId": "fake.primevideo", "app_type": 2, "name": "Prime Video"},
    {"appId": "fake.tvplus", "app_type": 4, "name": "Samsung TV Plus"},
]


def log(message):
    print(message, flush=True)


def local_ip():
    probe = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        probe.connect(("192.0.2.1", 9))  # No packets are sent; this only picks the outgoing interface.
        return probe.getsockname()[0]
    except OSError:
        return "127.0.0.1"
    finally:
        probe.close()


class FakeTv:
    def __init__(self, args):
        self.args = args
        self.tokens = set()
        self.ip = local_ip()

    def device_info(self):
        return {
            "device": {
                "name": self.args.name,
                "modelName": "FAKE55Q60",
                "type": "Samsung SmartTV",
                "wifiMac": "02:00:00:5a:4d:01",
                "TokenAuthSupport": "true",
                "PowerState": "on",
                "ip": self.ip,
                "udn": f"uuid:{self.args.udn}",
            },
            "id": f"uuid:{self.args.udn}",
            "name": self.args.name,
            "type": "Samsung SmartTV",
            "uri": f"http://{self.ip}:8001/api/v2/",
            "version": "2.0.25",
        }


def rest_handler(tv):
    class Handler(BaseHTTPRequestHandler):
        def log_message(self, *_):
            pass

        def reply(self, status, body):
            data = json.dumps(body).encode()
            self.send_response(status)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

        def do_GET(self):
            if self.path.rstrip("/") == "/api/v2":
                self.reply(200, tv.device_info())
            else:
                self.reply(404, {"code": 404, "message": "Not found"})

        def do_POST(self):
            prefix = "/api/v2/applications/"
            if self.path.startswith(prefix):
                app_id = self.path[len(prefix):]
                if any(app["appId"] == app_id for app in APPS):
                    log(f"REST   launch app {app_id}")
                    self.reply(200, {"ok": True})
                else:
                    self.reply(404, {"code": 404, "message": f"No app {app_id}"})
            else:
                self.reply(404, {"code": 404, "message": "Not found"})

    return Handler


# --- WebSocket server -----------------------------------------------------------------------

def read_exact(conn, count):
    data = b""
    while len(data) < count:
        chunk = conn.recv(count - len(data))
        if not chunk:
            raise ConnectionError("closed")
        data += chunk
    return data


def read_frame(conn):
    first, second = read_exact(conn, 2)
    opcode, length = first & 0x0F, second & 0x7F
    if length == 126:
        length = struct.unpack(">H", read_exact(conn, 2))[0]
    elif length == 127:
        length = struct.unpack(">Q", read_exact(conn, 8))[0]
    mask = read_exact(conn, 4) if second & 0x80 else b"\0\0\0\0"
    payload = bytes(b ^ mask[i % 4] for i, b in enumerate(read_exact(conn, length)))
    return opcode, payload


def send_frame(conn, payload, opcode=0x1):
    if isinstance(payload, str):
        payload = payload.encode()
    header = bytes([0x80 | opcode])
    if len(payload) < 126:
        header += bytes([len(payload)])
    elif len(payload) < 65536:
        header += bytes([126]) + struct.pack(">H", len(payload))
    else:
        header += bytes([127]) + struct.pack(">Q", len(payload))
    conn.sendall(header + payload)


def send_event(conn, event, data=None, **extra):
    message = {"event": event, "data": data if data is not None else {}}
    message.update(extra)
    send_frame(conn, json.dumps(message))


def handle_websocket(tv, conn):
    request = b""
    while b"\r\n\r\n" not in request:
        chunk = conn.recv(4096)
        if not chunk:
            return
        request += chunk
    lines = request.decode("latin-1").split("\r\n")
    path = lines[0].split(" ")[1]
    headers = {k.strip().lower(): v.strip() for k, _, v in (line.partition(":") for line in lines[1:] if ":" in line)}
    accept = base64.b64encode(hashlib.sha1((headers.get("sec-websocket-key", "") + WS_GUID).encode()).digest()).decode()
    conn.sendall(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
                  f"Sec-WebSocket-Accept: {accept}\r\n\r\n").encode())

    from urllib.parse import parse_qs, urlparse
    url = urlparse(path)
    query = parse_qs(url.query)
    name = base64.b64decode(query.get("name", [""])[0] or b"").decode("utf-8", "replace") or "unknown"
    token = query.get("token", [None])[0]
    if not url.path.endswith("/samsung.remote.control"):
        log(f"WS     rejected channel {url.path}")
        return

    if token in tv.tokens:
        log(f"WS     {name} connected with its saved token")
    else:
        if tv.args.deny:
            log(f"WS     pairing request from {name}: refusing (--deny)")
            send_event(conn, "ms.channel.unauthorized")
            return
        log(f"WS     pairing request from {name}: allowing in 3 seconds, like accepting the TV prompt")
        threading.Event().wait(3)
        token = str(secrets.randbelow(90000000) + 10000000)
        tv.tokens.add(token)
    send_event(conn, "ms.channel.connect", {"id": secrets.token_hex(8), "token": token, "clients": []})
    if not tv.args.no_text_field:
        send_event(conn, "ms.remote.imeStart")

    while True:
        opcode, payload = read_frame(conn)
        if opcode == 0x8:
            send_frame(conn, b"", 0x8)
            log("WS     closed")
            return
        if opcode == 0x9:
            send_frame(conn, payload, 0xA)
            continue
        if opcode != 0x1:
            continue
        message = json.loads(payload)
        method, params = message.get("method"), message.get("params", {})
        if method == "ms.remote.control":
            kind = params.get("TypeOfRemote")
            if kind == "SendRemoteKey":
                log(f"KEY    {params.get('Cmd'):8} {params.get('DataOfCmd')}")
            elif kind == "SendInputString":
                log(f"TEXT   {base64.b64decode(params.get('Cmd', '')).decode('utf-8', 'replace')!r}")
            elif kind == "SendInputEnd":
                log("TEXT   (done)")
        elif method == "ms.channel.emit":
            event = params.get("event")
            if event == "ed.installedApp.get":
                send_event(conn, "ed.installedApp.get", {"data": APPS}, **{"from": "host"})
            elif event == "ed.apps.launch":
                log(f"WS     launch app {params.get('data', {}).get('appId')}")
        else:
            log(f"WS     unhandled {message}")


def serve_websocket(tv, certificate, key):
    context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    context.load_cert_chain(certificate, key)
    listener = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    listener.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    listener.bind(("0.0.0.0", 8002))
    listener.listen()
    while True:
        raw, address = listener.accept()

        def run(raw=raw):
            try:
                with context.wrap_socket(raw, server_side=True) as conn:
                    handle_websocket(tv, conn)
            except (ConnectionError, ssl.SSLError, OSError, ValueError) as error:
                log(f"WS     connection ended: {error}")

        threading.Thread(target=run, daemon=True).start()


def serve_ssdp(tv):
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM, socket.IPPROTO_UDP)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    if hasattr(socket, "SO_REUSEPORT"):
        sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEPORT, 1)
    sock.bind(("", 1900))
    membership = socket.inet_aton("239.255.255.250") + socket.inet_aton("0.0.0.0")
    sock.setsockopt(socket.IPPROTO_IP, socket.IP_ADD_MEMBERSHIP, membership)
    while True:
        data, address = sock.recvfrom(4096)
        text = data.decode("utf-8", "replace")
        if text.startswith("M-SEARCH") and SEARCH_TARGET in text:
            reply = ("HTTP/1.1 200 OK\r\nCACHE-CONTROL: max-age=1800\r\nEXT:\r\n"
                     f"LOCATION: http://{tv.ip}:8001/api/v2/\r\nSERVER: FakeTizen/1.0 UPnP/1.0\r\n"
                     f"ST: {SEARCH_TARGET}\r\nUSN: uuid:{tv.args.udn}::{SEARCH_TARGET}\r\n\r\n")
            sock.sendto(reply.encode(), address)


def make_certificate(folder):
    certificate, key = os.path.join(folder, "tv.crt"), os.path.join(folder, "tv.key")
    subprocess.run(
        ["openssl", "req", "-x509", "-newkey", "rsa:2048", "-nodes", "-days", "30",
         "-subj", "/CN=SmartViewSDK", "-keyout", key, "-out", certificate],
        check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
    )
    return certificate, key


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--name", default="[TV] Fake Samsung")
    parser.add_argument("--deny", action="store_true", help="refuse pairing, like choosing Deny on the TV")
    parser.add_argument("--no-text-field", action="store_true", help="don't report an open text field")
    parser.add_argument("--no-ssdp", action="store_true", help="don't answer discovery (test Add by IP)")
    parser.add_argument("--udn", default="0f6e7a52-5a4d-4f00-8000-000000000001",
                        help="device UUID, the identity the app uses to find the TV again after an IP change")
    args = parser.parse_args()
    tv = FakeTv(args)

    with tempfile.TemporaryDirectory() as folder:
        try:
            certificate, key = make_certificate(folder)
        except (OSError, subprocess.CalledProcessError):
            sys.exit("The openssl command is needed to create the TV's certificate.")
        threading.Thread(target=serve_websocket, args=(tv, certificate, key), daemon=True).start()
        if not args.no_ssdp:
            threading.Thread(target=serve_ssdp, args=(tv,), daemon=True).start()
        log(f"Fake Samsung TV '{args.name}' at {tv.ip} (REST 8001, WebSocket 8002). Press Ctrl+C to stop.")
        try:
            ThreadingHTTPServer(("0.0.0.0", 8001), rest_handler(tv)).serve_forever()
        except KeyboardInterrupt:
            pass


if __name__ == "__main__":
    main()
