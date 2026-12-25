<p align="center">
  <img src="docs/whatsgo-icon-readme.svg" alt="WhatsGo logo" width="100" />
</p>

<h1 align="center">WhatsGo</h1>

<h3 align="center">Your chats. More control.</h3>

<p align="center">
  An open-source WhatsApp companion for Android.<br />
  Privacy controls, extra messaging features and a native Material 3 interface.
</p>

<p align="center">
  <a href="https://github.com/adithyanlabs/WhatsGo/releases"><img src="https://img.shields.io/github/v/release/adithyanlabs/WhatsGo?include_prereleases&label=Release&style=flat-square" alt="Latest release" /></a>
  <a href="https://github.com/adithyanlabs/WhatsGo/releases"><img src="https://img.shields.io/github/downloads/adithyanlabs/WhatsGo/total?style=flat-square" alt="Total downloads" /></a>
  <a href="https://github.com/adithyanlabs/WhatsGo/stargazers"><img src="https://img.shields.io/github/stars/adithyanlabs/WhatsGo?style=flat-square" alt="GitHub stars" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-blue?style=flat-square" alt="GPL-3.0 license" /></a>
  <img src="https://img.shields.io/badge/Android-7.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 7.0 and newer" />
</p>

<p align="center">
  <a href="https://github.com/adithyanlabs/WhatsGo/releases"><img src="https://img.shields.io/badge/Download-WhatsGo_APK-1B5E20?style=for-the-badge&logo=android&logoColor=white" alt="Download WhatsGo APK" /></a>
  <a href="https://t.me/whatsgocommunity"><img src="https://img.shields.io/badge/Join_the-Community-26A5E4?style=for-the-badge&logo=telegram&logoColor=white" alt="Join the Telegram community" /></a>
</p>

<p align="center">
  <sub>Android 7.0+ · ARM64 · Early alpha</sub>
</p>

<p align="center">
  <img src="docs/screenshots/chats.jpg" alt="WhatsGo chat list" width="44%" />
  <img src="docs/screenshots/chat.jpg" alt="WhatsGo conversation screen" width="44%" />
</p>
<p align="center"><sub>Chat list · Conversation</sub></p>

## Features

### Privacy

- Send read receipts when you reply.
- Hide typing indicators and online status.

### Messaging

- View the edit history of messages.
- Access chats, groups and channels.
- View and share status updates.
- Make voice and video calls (experimental).

### Media

- Send audio files as voice notes.
- Share media in its original quality.
- Create stickers with sound.
- Save profile photos and statuses.

### Personalization

- Custom themes.
- Material 3 interface.

<p align="center">
  <img src="docs/screenshots/sticker.jpg" alt="WhatsGo sticker maker" width="44%" />
  <img src="docs/screenshots/link.jpg" alt="WhatsGo account linking screen" width="44%" />
</p>
<p align="center"><sub>Sticker maker · Companion device setup</sub></p>

## Download

| Build | Description | Download |
| --- | --- | --- |
| Alpha | Versioned alpha releases. | [GitHub Releases](https://github.com/adithyanlabs/WhatsGo/releases) |
| Nightly | Latest changes from `development`. For testing. | [Nightly build](https://github.com/adithyanlabs/WhatsGo/releases/tag/nightly) |

Download APKs from this repository. SHA-256 checksums are included with releases.

### Requirements

- Android 7.0 or newer.
- A 64-bit ARM (`arm64-v8a`) Android device.
- An existing WhatsApp account.

### Getting started

1. Download `WhatsGo.apk` from a versioned release.
2. Install the APK. Android may ask you to allow installation from your browser or file manager.
3. Open WhatsGo and follow the account-linking instructions shown in the app.
4. Complete the linking process using **Linked devices** in your official WhatsApp app.

To disconnect WhatsGo, remove it from **Linked devices** in the official WhatsApp app.

## Support and contributions

- [Telegram community](https://t.me/whatsgocommunity)
- [Bug reports and feature requests](https://github.com/adithyanlabs/WhatsGo/issues)
- [Pull requests](https://github.com/adithyanlabs/WhatsGo/pulls)

For bug reports, include the app version, Android version and steps to reproduce the issue. Remove private data from logs and screenshots.

If you like WhatsGo, consider starring the repository.

## For developers

<details>
<summary><b>Technology stack</b></summary>

| Component | Technology |
| --- | --- |
| Android app | Kotlin, Jetpack Compose, Material 3 |
| Messaging engine | Go, [hypermeow](https://github.com/polymorfa/hypermeow) (a fork of whatsmeow) |
| Native bridge | gomobile |
| Local storage | SQLite and Room |
| Build system | Gradle |

</details>

<details>
<summary><b>Build from source</b></summary>

Requirements: JDK 17, Android SDK and NDK, Go 1.26.5, gomobile and `patch`.

The build script applies the fixes in `go/patches` to a copy of the WhatsApp library.

```bash
git clone https://github.com/adithyanlabs/WhatsGo.git
cd WhatsGo
tools/build_engine.sh -target=android/arm64 -androidapi 24 -o ../app/libs/engine.aar
./gradlew assembleDebug
```

APK:

```text
app/build/outputs/apk/debug/app-debug.apk
```

</details>

<details>
<summary><b>Project structure</b></summary>

```text
app/     Android application
go/      Go messaging engine
proto/   Engine event definitions
tools/   Code generation scripts
docs/    Documentation and assets
gradle/  Gradle wrapper and version catalog
```

</details>

## Credits

Thanks to [whatsmeow](https://github.com/tulir/whatsmeow) and [hypermeow](https://github.com/polymorfa/hypermeow).

## Disclaimer

WhatsGo is an independent project. It is not affiliated with, endorsed by, or associated with WhatsApp or Meta. WhatsApp is a trademark of its owner. WhatsGo relies on an unofficial implementation of the WhatsApp Web API, and using it may result in account restrictions or bans.

## License

Copyright © 2026 Adithyan

WhatsGo is licensed under the [GNU General Public License v3.0](LICENSE) and is provided without warranty.

> **Important:** WhatsGo is an unofficial, independent client. It is not affiliated with WhatsApp or Meta. Using unofficial clients may lead to account restrictions or bans. Alpha builds may contain bugs.
