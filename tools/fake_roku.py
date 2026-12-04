#!/usr/bin/env python3
"""A fake Roku TV (or streaming stick) for testing TVControl without a real Roku.

It serves Roku's External Control Protocol (ECP) on port 8060:
  GET  /query/device-info, /query/apps, /query/active-app
  POST /keypress/<key>, /keydown/<key>, /keyup/<key>, /launch/<app id>
and answers SSDP searches for roku:ecp, so it shows under Nearby TVs.

Usage:
  python3 tools/fake_roku.py [--name "Fake Roku TV"] [--stick] [--limited] [--no-ssdp]

  --stick    act as a streaming stick: no power, volume, channel or input keys
  --limited  refuse every request with HTTP 403, like "Control by mobile apps" turned off

Run it on a computer on the same Wi-Fi as the phone, then pick it under Nearby TVs or use
Add by IP with the computer's address. Needs Python 3.9+.
"""
import argparse
import socket
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import unquote
from xml.sax.saxutils import escape

TV_ONLY_KEYS = {
    "PowerOn", "PowerOff", "Power", "VolumeUp", "VolumeDown", "VolumeMute", "ChannelUp", "ChannelDown",
    "InputTuner", "InputHDMI1", "InputHDMI2", "InputHDMI3", "InputHDMI4", "InputAV1",
}
APPS = [
    ("12", "appl", "Netflix"),
    ("13", "appl", "Amazon Video on Demand"),
    ("90001", "appl", "YouTube"),  # Made-up IDs; only Netflix 12 and Prime Video 13 are verified.
    ("90002", "appl", "The Roku Channel"),
]
INPUTS = [
    ("tvinput.hdmi1", "tvin", "Blu-ray player"),
    ("tvinput.hdmi2", "tvin", "HDMI 2"),
    ("tvinput.dtv", "tvin", "Antenna TV"),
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


class FakeRoku:
    def __init__(self, args):
        self.args = args
        self.ip = local_ip()
        self.powered_on = True
        self.active_app = None
        self.lock = threading.Lock()

    @property
    def apps(self):
        return APPS if self.args.stick else INPUTS + APPS

    def device_info(self):
        is_tv = "false" if self.args.stick else "true"
        power = "PowerOn" if self.powered_on else "Ready"
        return f"""<?xml version="1.0" encoding="UTF-8" ?>
<device-info>
    <vendor-name>Roku</vendor-name>
    <model-name>{'Roku Express' if self.args.stick else 'Fake Roku TV'}</model-name>
    <is-tv>{is_tv}</is-tv>
    <is-stick>{'true' if self.args.stick else 'false'}</is-stick>
    <serial-number>{escape(self.args.serial)}</serial-number>
    <wifi-mac>02:00:00:52:4b:01</wifi-mac>
    <ethernet-mac>02:00:00:52:4b:02</ethernet-mac>
    <user-device-name>{escape(self.args.name)}</user-device-name>
    <power-mode>{power}</power-mode>
    <supports-ecs-textedit>true</supports-ecs-textedit>
</device-info>
"""

    def apps_xml(self):
        rows = "".join(f'    <app id="{i}" type="{t}" version="1.0.0">{escape(n)}</app>\n' for i, t, n in self.apps)
        return f'<?xml version="1.0" encoding="UTF-8" ?>\n<apps>\n{rows}</apps>\n'

    def active_app_xml(self):
        app = next((a for a in self.apps if a[0] == self.active_app), None)
        row = f'    <app id="{app[0]}" type="{app[1]}" version="1.0.0">{escape(app[2])}</app>\n' if app else "    <app>Roku</app>\n"
        return f'<?xml version="1.0" encoding="UTF-8" ?>\n<active-app>\n{row}</active-app>\n'


def handler(tv):
    class Handler(BaseHTTPRequestHandler):
        def log_message(self, *_):
            pass

        def reply(self, status, body="", content_type="text/xml; charset=utf-8"):
            data = body.encode()
            self.send_response(status)
            self.send_header("Content-Type", content_type)
            self.send_header("Content-Length", str(len(data)))
            self.send_header("Server", "Roku/12.0.0 UPnP/1.0 Roku/12.0.0")
            self.end_headers()
            self.wfile.write(data)

        def refused(self):
            if tv.args.limited:
                log(f"403    {self.command} {self.path} (Control by mobile apps is off)")
                self.reply(403, "ECP command not allowed", "text/plain")
                return True
            return False

        def do_GET(self):
            if self.refused():
                return
            with tv.lock:
                routes = {
                    "/query/device-info": tv.device_info,
                    "/query/apps": tv.apps_xml,
                    "/query/active-app": tv.active_app_xml,
                }
                route = routes.get(self.path.rstrip("/"))
                if route:
                    self.reply(200, route())
                else:
                    self.reply(404, "")

        def do_POST(self):
            if self.refused():
                return
            parts = self.path.lstrip("/").split("/", 1)
            if len(parts) != 2:
                self.reply(404, "")
                return
            action, argument = parts[0], unquote(parts[1])
            with tv.lock:
                if action in ("keypress", "keydown", "keyup"):
                    self.key(action, argument)
                elif action == "launch":
                    if any(app_id == argument for app_id, _, _ in tv.apps):
                        tv.active_app = argument
                        log(f"LAUNCH {argument}")
                        self.reply(200)
                    else:
                        log(f"LAUNCH {argument} (not installed)")
                        self.reply(404, "")
                else:
                    self.reply(404, "")

        def key(self, action, key):
            if key.startswith("Lit_"):
                log(f"TEXT   {key[4:]!r}")
                self.reply(200)
                return
            if tv.args.stick and key in TV_ONLY_KEYS:
                log(f"KEY    {action} {key} (ignored: a stick can't do this)")
                self.reply(200)
                return
            if key == "PowerOff":
                tv.powered_on = False
            elif key == "PowerOn":
                tv.powered_on = True
            elif key == "Home":
                tv.active_app = None
            log(f"KEY    {action:8} {key}" + ("" if key not in ("PowerOn", "PowerOff") else f"  -> power {'on' if tv.powered_on else 'standby'}"))
            self.reply(200)

    return Handler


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
        if text.startswith("M-SEARCH") and "roku:ecp" in text:
            reply = ("HTTP/1.1 200 OK\r\nCache-Control: max-age=3600\r\nST: roku:ecp\r\n"
                     f"Location: http://{tv.ip}:8060/\r\nUSN: uuid:roku:ecp:{tv.args.serial}\r\n\r\n")
            sock.sendto(reply.encode(), address)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--name", default="Fake Roku TV")
    parser.add_argument("--stick", action="store_true", help="act as a streaming stick, not a TV")
    parser.add_argument("--limited", action="store_true", help="refuse requests, like Control by mobile apps off")
    parser.add_argument("--no-ssdp", action="store_true", help="don't answer discovery (test Add by IP)")
    parser.add_argument("--serial", default="FAKE0000001",
                        help="serial number, the identity the app uses to find the Roku again after an IP change")
    args = parser.parse_args()
    tv = FakeRoku(args)
    if not args.no_ssdp:
        threading.Thread(target=serve_ssdp, args=(tv,), daemon=True).start()
    kind = "streaming stick" if args.stick else "TV"
    log(f"Fake Roku {kind} '{args.name}' at {tv.ip}:8060. Press Ctrl+C to stop.")
    try:
        ThreadingHTTPServer(("0.0.0.0", 8060), handler(tv)).serve_forever()
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
