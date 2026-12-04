# TVControl

**An open-source, vibe-coded Android remote for Android TV, Google TV, LG webOS, Samsung Tizen, and Roku.** This is a personal project built with AI-assisted coding and tested on real hardware. The remote runs on **Android phones and tablets (Android 8.0 or later)** and controls compatible TVs on your local network.

[GitHub Releases](https://github.com/jurim007/android-tv-remote/releases) · [Setup guide](#setup-guide) · [Supported TVs](#supported-tvs) · [Roadmap](#roadmap) · [MIT license](LICENSE)

<p>
  <img src="docs/screenshots/remote-dpad.jpg" alt="TVControl with a D-pad, two rows of app shortcuts, and volume and channel controls" width="230">
  <img src="docs/screenshots/remote-swipe-pad.jpg" alt="TVControl with the swipe pad, voice search, and eight app shortcuts" width="230">
  <img src="docs/screenshots/remote-two-shortcuts.jpg" alt="TVControl with two full-width app shortcuts and an expanded D-pad" width="230">
</p>

## What you can do

- Navigate with an on-screen **D-pad** or **swipe pad**, with Back, Home, and power controls.
- Adjust volume and channels, mute the TV, and open its native Inputs menu on compatible devices.
- Send text and delete characters in a focused TV text field. Use your phone’s microphone for TV voice search on supported devices.
- Launch up to eight apps per TV from the remote. Shortcuts support bundled logos, custom images, and drag-to-reorder.
- Save multiple TVs and customize which controls appear, whether buttons vibrate, and whether the phone’s volume keys control the TV.

## Setup guide

### 1. Install TVControl

Download the APK from [GitHub Releases](https://github.com/jurim007/android-tv-remote/releases) when a release is available, or [build the debug APK](#build-from-source). Open the APK on your Android device and follow Android’s installation prompt.

### 2. Find your TV

Turn on your TV and connect it and your phone to the same local network. In TVControl, tap the TV selector at the top, then tap **+**. **Nearby TVs** lists every supported TV it finds, each with its platform. Choose **Pair** next to your TV. If discovery doesn’t find it, enter the TV’s local IP address or hostname and tap **Add by IP**; TVControl detects which kind of TV answers at that address.

### 3. Pair and connect

How you pair depends on the TV:

- **Android TV and Google TV** display a six-character pairing code. Enter the code currently shown on the TV, optionally edit the TV name, and tap **Pair and connect**.
- **LG webOS and Samsung** TVs show a connection request. Accept it with the TV’s own remote; there’s no code to enter.
- **Roku** devices need no pairing. They connect as soon as you choose them.

The status dot turns green when the remote is connected. Choose a saved TV from the top selector to switch devices, or go to **Remote settings → Devices → Manage TVs** to rename or remove one.

<p>
  <img src="docs/screenshots/discover-tv.jpg" alt="TVControl showing a nearby TV and a manual IP entry field" width="230">
  <img src="docs/screenshots/enter-pairing-code.jpg" alt="TVControl pairing form with the TV name and six-character code fields" width="230">
  <img src="docs/screenshots/connected-tv.jpg" alt="TVControl confirming it connected to the TCL TV" width="230">
</p>

<details>
<summary>What the pairing prompt looks like on the TV</summary>

<img src="docs/screenshots/tv-pairing-prompt.png" alt="Android TV pairing prompt with an example six-character code" width="640">

</details>

## Using the remote

| Control | How it works |
| --- | --- |
| **Button D-pad** | Tap an arrow to move once, or hold it to repeat. Tap **OK** to select. |
| **Touchpad** | Swipe to move, swipe and hold to repeat, or tap to select. |
| **Type** | Focus a text field on the TV and open **Type** on your phone. **Send text** transfers text and keeps the dialog open. **Enter** sends any draft, runs the TV field’s action (such as Search or Done) when available, and closes the dialog. The delete icon erases a character on the TV. |
| **Microphone** | Tap the mic between Back and Home, grant microphone access if prompted, and speak. TVControl sends the audio to the paired TV for processing. Tap **Stop** to finish. Recording also stops when you leave the remote or after 20 seconds. |
| **Source** | Opens the TV’s native Inputs panel where supported. Navigate with the D-pad or swipe pad and select an input. On Roku TVs, each press switches to the next input instead. See the [TCL setup](#source-on-tcl-tvs) if your TV ignores the standard Source key. |

### Customize the layout

Open **Remote settings** from the TV selector. Switch between **D-pad** and **Touchpad** on the home screen. In **Remote settings → Remote layout**, turn off **Show Navigation Mode Selector** to hide the selector while keeping the current mode. You can also toggle the TV type badge, volume, channels, Mute, Source, app shortcuts, and the microphone. Controls the selected TV can’t use, such as the microphone on webOS, are hidden along with their settings. The navigation pad expands into the space freed by hidden side controls. With the microphone shown, it stays in place and appears dimmed until a voice-capable TV is connected.

Each saved TV keeps its own layout, including D-pad or Touchpad and the phone volume buttons setting, so switching TVs switches the layout too. A newly added TV starts with the layout you were using. With no TV selected, these settings change the default layout. Vibration applies to every TV.

Under **Button behavior**, vibration starts on and phone volume-key control starts off. Enable **Phone volume buttons** to adjust a connected TV that supports volume control. **Restore defaults** asks for confirmation and resets the selected TV’s layout and shortcuts, plus vibration. Other TVs keep their layouts, and paired TVs stay saved.

<p>
  <img src="docs/screenshots/remote-settings.jpg" alt="Remote settings overview with direct links to layout, shortcuts, button behavior, devices, and app information" width="230">
  <img src="docs/screenshots/remote-single-rocker.jpg" alt="The D-pad expands when only the volume rocker is shown" width="230">
  <img src="docs/screenshots/remote-minimal.jpg" alt="A minimal remote with both side controls and shortcuts hidden" width="230">
</p>

## TV app shortcuts

Choose a saved TV, then go to **Remote settings → TV app shortcuts**. Each TV has its own list. Android TV starts with YouTube, Netflix, Prime Video, and Disney+. webOS, Samsung, and Roku TVs report their installed apps, so their default shortcuts come from what the TV actually has, and suggestions list only those apps. You can save up to eight shortcuts in two rows of up to four, and each row fills the available width.

1. Tap **Add TV app** and start typing the app name. Select a suggestion to fill in the app name and its ID. For an app outside the catalog, enter the package ID (Android TV) or app ID (other TVs) for the version installed on your TV.
2. Keep the matched logo, use **Choose image** to import a PNG, JPEG, WebP, or SVG, or use **HTTPS SVG / image link** to paste a direct link. SVGs use the theme’s icon color. Use **Remove image** while editing to return to the matched logo.
3. Tap **Add app**. Tap a shortcut in settings to **Edit** or **Remove** it, or touch and hold it before dragging to reorder. Removal asks for confirmation. **Restore default shortcuts** brings back the four bundled entries for the current TV.

Existing shared shortcuts move to the selected saved TV, or to the first saved TV if none was selected. If you had no saved TVs, the shortcuts follow the first TV you pair.

<p>
  <img src="docs/screenshots/manage-shortcuts.jpg" alt="TV app shortcuts settings" width="230">
  <img src="docs/screenshots/shortcut-suggestions.jpg" alt="Typing an app name brings up a DAZN suggestion" width="230">
  <img src="docs/screenshots/add-shortcut.jpg" alt="The selected DAZN suggestion fills the package ID and shows the bundled icon preview" width="230">
</p>

### When a shortcut won’t launch

Confirm that the app is installed on the TV and that its package ID matches the TV version. Known apps such as YouTube and Netflix use built-in launch links. Other shortcuts use a package-launch link, which some TV software needs a handler to open.

If a package-ID shortcut fails, install and open [AVA Connect](https://play.google.com/store/apps/details?id=com.ava.connect) **on the TV**, complete the setup and permissions it requests, then try again. The core remote works over normal pairing without AVA Connect. [AVA Connect setup guide](https://support.ava.com/hc/en-us/articles/38717944348061-Fix-for-Google-TV-Android-TV-App-Launching-Broken-by-Google-s-Play-Store-Update-in-August-2026)

### Source on TCL TVs

On the tested **TCL 55P69K**, the firmware ignores the standard Source key over the network. With AVA Connect set up on the TV, connect in TVControl and enable **Remote settings → Devices → TCL Inputs via AVA Connect**. This setting applies only to that paired TV. Tap **Source** to open the built-in Inputs panel, then navigate to the input you want. Source behavior varies across TV models and firmware.

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| TV is missing from **Nearby TVs** | Check that both devices are on the same local network. Guest Wi-Fi can block communication between devices. Try **Add by IP** if discovery is unavailable. |
| Pairing code is rejected | Start pairing again and enter the new six-character code shown on the TV. |
| Remote buttons don’t respond | Confirm the status dot is green and the correct TV is selected. If the TV rejects its saved pairing, choose **Pair again** from the TV selector and enter the new code. If the TV’s address changed (for example after a router restart), TVControl shows **Reconnecting…** and finds it again on its own, keeping its pairing, layout, and shortcuts. It only reconnects to the same TV, recognized by its own identifier, never by name. If that doesn’t work, pair using its new address. |
| Text or backspace does nothing | Focus an editable field on the TV first. Text input support can vary by TV app. |
| Mic is dimmed or missing | Check **Show microphone** under **Remote layout**, connect to a TV that advertises voice support, and allow TVControl to use the phone’s microphone. Only Android TV and Google TV accept voice from the phone. |
| A Roku refuses commands | On the Roku, open **Settings → System → Advanced system settings → Control by mobile apps** and turn on network access. |
| A webOS or Samsung TV won’t turn on | Wake-on-LAN must be allowed on the TV. On LG, turn on **Turn on via Wi-Fi** (or **Mobile TV On**). On Samsung, turn on **Power On with Mobile** in the network settings. |

## Supported TVs

| TV | Connection | Not supported |
| --- | --- | --- |
| **Android TV and Google TV** | Android TV Remote protocol with a pairing code. Google TV is told apart by its home screen. | — |
| **LG webOS** (including webOS Hub TVs from other brands) | LG’s second-screen API, approved with an on-screen prompt. Wake-on-LAN turns the TV on. | Voice search. Typing into apps that draw their own keyboard, such as YouTube. |
| **Samsung Tizen** (2016 and later) | Samsung’s remote WebSocket API, approved with an on-screen prompt. Wake-on-LAN turns the TV on. | Voice search. Deleting text from the phone. Older non-Tizen Samsung TVs. |
| **Roku TVs and players** | Roku External Control Protocol (ECP); no pairing. | Voice search. Source can’t open an input list, so it moves to the next input. Roku sticks and boxes can’t control TV power, volume, channels, or inputs, so those controls are hidden for them. |

### Test without a TV

`tools/` has two small fake TVs written in Python 3, with no dependencies. Run one on a computer on the same Wi-Fi as your phone, then pick it under **Nearby TVs** or use **Add by IP** with the computer’s address. Each prints the keys, text, and app launches it receives.

```bash
python3 tools/fake_samsung_tv.py   # Samsung Tizen; needs the openssl command
python3 tools/fake_roku.py         # Roku TV; add --stick for a streaming stick
```

`fake_samsung_tv.py --deny` refuses pairing, and `fake_roku.py --limited` refuses commands, like a Roku with **Control by mobile apps** turned off. Use `--no-ssdp` with either to test **Add by IP**. `fake_roku.py --serial` and `fake_samsung_tv.py --udn` set the identifier TVControl uses to find a TV again after its address changes.

## Roadmap

These features are planned and are not available yet.

- [ ] Broader testing on real Samsung and Roku TVs.
- [ ] Broader testing across Android TV and Google TV models, especially for Source, voice search, and package-ID app launches.

## Build from source

TVControl is built with Kotlin, Jetpack Compose, and Material 3. Use **JDK 17** and install **Android SDK Platform 36**. Open the project in Android Studio or run the Gradle wrapper from the repository root.

```bash
git clone https://github.com/jurim007/android-tv-remote.git
cd android-tv-remote
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. To install it on a connected Android phone, run `adb install -r app/build/outputs/apk/debug/app-debug.apk`. On Windows, use `gradlew.bat` in place of `./gradlew`.

Android TV discovery uses mDNS; webOS, Samsung, and Roku discovery use SSDP. New Android TV pairings use a unique client certificate and private key stored locally outside Android backups. The app pins each Android TV, webOS, and Samsung TV’s TLS certificate for subsequent connections. Roku and Samsung’s setup API only speak plain HTTP, so TVControl uses its own small HTTP client for them that connects only to local network addresses; all other unencrypted traffic stays blocked. Existing pairings keep their previous identity until you pair that TV again. DataStore holds saved TVs and local preferences.

### Versioning

Use GitHub release tags in the form `vMAJOR.MINOR.PATCH`, starting with `v1.0.0`. Major releases cover substantial changes such as a new TV platform, minor releases introduce features, and patches cover fixes and small UI changes. Build the APK from the release tag before attaching it to GitHub Releases.

The **About** section displays the version embedded at build time. Gradle reads the workflow’s tag in GitHub Actions. Local builds use the latest reachable version tag. The fallback version is `1.0.0`. For a local override, use `-PreleaseVersion=1.2.3`.

## Contributing and license

TVControl is released under the [MIT License](LICENSE). Forks, pull requests, and bug reports are welcome. For device-specific issues, include the TV model, its OS version, the TVControl version, and steps to reproduce. [GitHub Issues](https://github.com/jurim007/android-tv-remote/issues)

Most bundled shortcut logos come from [Simple Icons](https://simpleicons.org/), including the Roku and Samsung marks used for The Roku Channel and Samsung TV Plus. The icons for built-in TV apps and inputs, such as Web Browser, Home Hub, and HDMI, come from Google's [Material Icons](https://fonts.google.com/icons) under the Apache License 2.0. The Roku test fixtures come from [python-rokuecp](https://github.com/ctalkington/python-rokuecp) under the MIT License. The [Prime Video mark](https://cdn.jsdelivr.net/npm/simple-icons@11.0.0/icons/primevideo.svg) comes from Simple Icons v11. The CloudStream SVG was contributed to the project. The remaining wordmarks listed here come from Wikimedia Commons. [Disney+](https://commons.wikimedia.org/wiki/File:Disney%2B_logo.svg) · [ESPN](https://commons.wikimedia.org/wiki/File:ESPN_wordmark.svg) · [Hulu](https://commons.wikimedia.org/wiki/File:Hulu_logo_(2018).svg) · [Peacock](https://commons.wikimedia.org/wiki/File:NBCUniversal_Peacock_Logo_(2026).svg) · [Pluto TV](https://commons.wikimedia.org/wiki/File:Pluto_TV_logo_2024.svg) · [Viki](https://commons.wikimedia.org/wiki/File:Rakuten_Viki_2022.svg)
