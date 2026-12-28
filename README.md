<p align="center">
  <img src=".github/assets/logo.svg" width="112" height="112" alt="OPUM Browser logo">
</p>

<h1 align="center">OPUM Browser</h1>

<p align="center">
  <b>A fast, private web browser for Android that you shape to the way you hold your phone.</b><br>
  No account. No ads. No tracking. Open source.
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0--or--later-1EA8FF" alt="License: GPL-3.0-or-later"></a>
  <img src="https://img.shields.io/badge/Android-12L%2B-1EA8FF" alt="Android 12L or newer">
  <img src="https://img.shields.io/badge/languages-21-1EA8FF" alt="21 languages">
  <a href="https://buymeacoffee.com/opum_labs"><img src="https://img.shields.io/badge/Buy%20me%20a%20coffee-%E2%98%95-FFDD00" alt="Buy me a coffee"></a>
</p>

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1_start.png" width="200" alt="The start page with a picture, favourites and tiles">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2_split.png" width="200" alt="Split screen: Wikipedia and a translator in one tab">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4_tabs.png" width="200" alt="Tab overview as a carousel over the start page picture, with a tab group next to the open tab">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/8_dark.png" width="200" alt="A web page in dark mode">
</p>

## Why OPUM Browser

🔒 **Private by design.** What you do stays on your device: no account, no analytics, no crash reporting, no Google Play
Services. The Web Filter blocks ads, trackers, pop-ups and cookie banners before they load.

✋ **Made for your thumb.** Put the bars where you can reach them, choose your buttons and gestures, and edit the menu
until it fits the way you use your phone.

🗂️ **Tabs that stay tidy.** A tab overview that zooms smoothly, tab groups, workspaces for work and home, and tabs that
archive themselves when you stop using them.

## Features

<table>
<tr>
<td width="50%" valign="top">

**Private by design**
- Web Filter for ads, trackers, pop-ups, cookie banners and overlays, with the filter lists you choose (EasyList,
  AdGuard and more), built on [adblock-rust](https://github.com/brave/adblock-rust)
- Block area: tap any part of a page to hide it for good, with undo
- A clear page when the Web Filter blocks a site, with one tap to go back or allow it
- Incognito mode with its own tabs and an optional lock
- App lock with fingerprint, face or PIN
- Encrypted backups, protected by a password only you know, also automatically every day or week
- Bookmark sync with Chrome, Firefox, Edge and Brave through [floccus](https://floccus.org), on your own server:
  WebDAV (Nextcloud files, a NAS), S3, Git or Nextcloud Bookmarks, optionally encrypted, one setup per workspace
- Import and export of bookmarks (HTML) and passwords (CSV) in the formats of the other browsers

**Yours to shape**
- Bars at the top or the bottom, your own buttons and button groups
- An editable menu with a quick bar
- Gestures on the screen edges for back, forward and switching tabs
- Button swipes: swipe from any bar button toward the page for an action you choose (open the tabs from the address
  bar, bookmark a page at once from the star), with a glowing trail that shows what will happen
- Scroll stick: a small joystick near your thumb scrolls and zooms pages, reader mode and SSH sessions (in any direction on wide pages, in the size you like), and in the tab overview chooses a tab and opens it
- Double tap a page to zoom to that spot, also where the page itself allows no zoom
- Light, dark and dark web pages; wallpaper colours or your own colour, text size and font
- Glass look: see-through bars with the page softly blurred behind them
- A Discover page shows what the app can do, with a switch or a button to try each feature; every setting can be found
  with the settings search

**A start page that works for you**
- Tiles for weather, notes, a to-do list, a calculator, world clock, exchange rates, news feeds, your read-later
  list, page changes and more, small or large
- Favourites as round icons, cards or large cards for big fingers
- The picture of the day from Wikipedia or Bing as background, if you like
- Home-screen widgets: a search field with voice, incognito and QR buttons, your bookmarks, your favourites and your
  read-later list, in the phone's wallpaper colours and hidden while the app lock is on

</td>
<td width="50%" valign="top">

**Tabs that stay tidy**
- Tab overview as carousel, grid, list or stack, with tab groups
- Workspaces: separate sets of tabs and logins
- Throw a tab away with a flick, undo when you close one by mistake
- Close duplicates and old tabs in one go
- Bigger cards on tablets, and closed groups shown as a stack of cards
- History per tab: hold Back to see the pages a tab went through and jump straight to any of them
- Split screen: two pages in one tab, side by side or one above the other, with a divider you drag
- Tab previews: spread two fingers on the tab bar and it opens into pictures of your pages

**Read, watch, listen**
- Reader mode, page and text translation, read aloud
- Read later: save articles to read offline, and pick up where you stopped
- Highlights and notes in pages and in the reader, in one list you can search and share
- Video helpers: full-screen controls, speed, picture-in-picture, background playback; the list of a page's videos shows quality, length and size, the longest first

**Handy tools**
- Screenshots in one tap, also of whole pages
- Image editor: crop and turn, arrows and highlighter, text, effects; hide names and faces before you share
- Text editor: undo and redo, find and replace, line numbers and colours for code; edit files on your servers over SSH
- QR code scanner in the address bar, also for codes in a picture; shows where a link leads before it opens
- Search on the open site right from the address bar, or keep its search as a search engine
- Desktop sites with one switch
- Fast download manager: loads larger files in several parts at once, with pause, resume and notifications; share a file link to "Download with OPUM Browser"
- Downloads checked on arrival: complete, all of the same version, and compared with the published checksum when there is one
- Watch a page, or a part of it, and get a notification when it changes; follow a price on a chart
- Tap a PDF link and read it right in the app, with your login on that site; download it only if you want to
- Save pages, print to PDF
- Viewers for images, PDF, comic books and text: sharp zoom, go to page, search in texts, read aloud, and they remember
  the place
- All pictures of a page in one list, with their sizes; save some or all at once
- Memos: quick notes that save themselves
- Your own user scripts, with an editor: line numbers, search, undo
- Audio player with speed, sleep timer and controls in the notification; page source with colours, line numbers and search
- SSH client (turn it on in Settings › General): looks like another workspace, with the browser's bars, the tab bar
  (when on) for the sessions, split screen with two sessions in one tab, a session overview in the tab overview's
  layouts (with search, selecting and mini mode) and a start screen like the start page
  (its menu and background; servers moved and put into folders like favourites, each with an icon: the system's logo,
  found on connecting, or a device such as NAS, switch or router); saved logins (user with password
  and/or key), Ed25519 keys, a key row you arrange yourself (up to five rows, own keys that type a text), terminal colours that follow the app theme or a scheme such as Solarized, Gruvbox, Dracula or Nord, file transfer (SFTP: browse the server's folders, download, upload, rename, delete; "Upload with SFTP" in the share sheet) and a fingerprint check

</td>
</tr>
</table>

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3_page.png" width="200" alt="A web page with the glass bars at the top and the bottom">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6_reader.png" width="200" alt="Reader mode with a highlight and a note">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5_block.png" width="200" alt="A site blocked by the Web Filter">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/7_ssh.png" width="200" alt="The SSH client's start screen with saved servers">
  <img src=".github/assets/screenshots/workspaces.png" width="200" alt="Workspaces">
  <img src=".github/assets/screenshots/menu.png" width="200" alt="The menu">
</p>

Works on phones and tablets, in portrait and landscape, with large text, right-to-left languages and screen readers.

## Help

Questions about a feature or something that doesn't work? See the [FAQ](docs/FAQ.md) ([Deutsch](docs/FAQ.de.md)). It is
also linked in the app under Settings > About > Help & FAQ.

## Privacy

The app has no account, no analytics, no ads and no crash reporting. Bookmark sync, if you set it up, talks only to
the server you enter. The privacy policy and terms are in
[`app/src/main/assets/notice/`](app/src/main/assets/notice/).

## Support

OPUM Browser is free and has no ads. If it is useful to you, you can
[buy the developer a coffee](https://buymeacoffee.com/opum_labs) ☕. The link is also in the app under Settings > About.

## For developers

<details>
<summary><b>Requirements and building</b></summary>

- Android 12L (API 32) or newer; targets API 37
- To build: Android Studio (its bundled JDK 17+ is enough), Android SDK 37

```bash
git clone https://github.com/OPUM-LABS/OPUM-Browser.git
cd OPUM-Browser
./gradlew :app:assembleDebug
```

The APK ends up in `app/build/outputs/apk/debug/` (`opum_browser-v<version>-debug.apk`).

| Build type | Package | Purpose |
|---|---|---|
| `debug` | `ch.opumlabs.opumbrowser` | everyday development |
| `release` | `ch.opumlabs.opumbrowser` | store builds (R8, shrunk resources); signed when `keystore.properties` exists |
| `qa` | `…opumbrowser.qa` | release code signed with the debug key, installs next to the app; for stability runs and benchmarks |
| `uitest` | `…opumbrowser.uitest` | target of the instrumented tests, so they never touch an installed app's data |

**Signed release:** copy `keystore.properties.example` to `keystore.properties` (git-ignored), fill it in, then:

```bash
./gradlew :app:bundleRelease     # Google Play (AAB)
./gradlew :app:assembleRelease   # APK
```

See [RELEASE.md](RELEASE.md) for the full release checklist.

</details>

<details>
<summary><b>Tests</b></summary>

```bash
./gradlew :app:testDebugUnitTest             # JVM unit tests
./gradlew :app:connectedUitestAndroidTest    # instrumented tests on a running emulator or device
```

More tools for the emulator:
- [tools/monkey](tools/monkey/README.md): random touch and swipe runs, also on the release code (`qa`)
- [tools/ui-smoke](tools/ui-smoke/README.md): opens the main screens, takes screenshots and checks the crash log
- [baselineprofile](baselineprofile/README.md): regenerates the baseline profile and runs the benchmarks

</details>

<details>
<summary><b>Project layout</b></summary>

| Path | Contents |
|---|---|
| `app/src/main/java/ch/opumlabs/opumbrowser/` | the app (Kotlin, Compose for the newer screens) |
| `app/src/main/java/ch/opumlabs/opumbrowser/web/` | browser activity, WebView, tabs, page handling |
| `app/src/main/java/ch/opumlabs/opumbrowser/web/filter/` | Web Filter (adblock-rust bridge, cosmetic filtering) |
| `app/src/main/java/ch/opumlabs/opumbrowser/ui/` | Compose UI: browser chrome, settings, onboarding, theme |
| `app/src/main/java/ch/opumlabs/opumbrowser/pref/store/` | settings stores |
| `app/src/main/java/ch/opumlabs/opumbrowser/data/sync/` | bookmark sync with floccus: XBEL file, encryption, merge, WebDAV / S3 / Git / Nextcloud (plain Kotlin, unit tested) |
| `app/src/main/java/ch/opumlabs/opumbrowser/sync/` | bookmark sync on the phone: settings, bookmark rows, when it runs |
| `app/src/main/assets/filter/` | built-in filter lists, site fixes and uBlock Origin resources |
| `native/adblock-jni/` | Rust JNI bridge to adblock-rust ([README](native/adblock-jni/README.md)) |
| `tools/ubo-resources/` | builds the uBlock Origin resources and site fixes ([README](tools/ubo-resources/README.md)) |
| `fastlane/metadata/` | store listing texts and screenshots |

The filter engine (`libopumadblock.so` in `app/src/main/jniLibs/`) is checked in, so a normal build needs no Rust
toolchain. To rebuild the filter engine after changing `native/adblock-jni`, run `native/adblock-jni/build.sh` (needs
Rust and `cargo-ndk`).

</details>

<details>
<summary><b>Third-party licences</b></summary>

The app uses AndroidX, Jetpack Compose, Media3, Glide, jsoup, Gson, OkHttp, JGit, Readability, zip4j, ZXing, adblock-rust, JSch,
Bouncy Castle, Termux's terminal-emulator and terminal-view (in `ssh/term`, Apache 2.0) and others.
Their licence texts are shipped in `app/src/main/assets/license/` and shown in the app under Settings > About > Open
source licenses.

</details>

## License

OPUM Browser is free software: you can redistribute it and/or modify it under the terms of the
[GNU General Public License](LICENSE) as published by the Free Software Foundation, either version 3 of the License, or
(at your option) any later version.

It is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty of
MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for more details.

SPDX-License-Identifier: `GPL-3.0-or-later`

---

<p align="center">© OPUM-Labs, Switzerland</p>
