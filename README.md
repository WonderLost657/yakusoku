<p align="center">
  <img src="app/src/main/ic_launcher-playstore.png" width="112" alt="Yakusoku logo" />
</p>

<h1 align="center">Yakusoku</h1>

<p align="center">
  A local-first, open-source Android app for discovering, tracking, streaming anime, and reading manga in one place—built on <a href="https://github.com/aniyomiapp/aniyomi">Aniyomi</a>.
</p>

<p align="center">
  <a href="https://github.com/WonderLost657/yakusoku/releases/latest">
    <img src="https://img.shields.io/github/v/release/WonderLost657/yakusoku?label=beta&color=D4AF6A&style=for-the-badge" alt="Latest Beta Release" />
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/github/license/WonderLost657/yakusoku?color=2A2E37&style=for-the-badge" alt="Apache 2.0 License" />
  </a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+" />
</p>

<p align="center">
  <a href="https://github.com/WonderLost657/yakusoku/releases/latest"><strong>Download Latest Beta APK</strong></a>
</p>

---

## About

**Yakusoku** is a personal hobby and learning project built on top of [Aniyomi](https://github.com/aniyomiapp/aniyomi). It brings anime and manga together under a unified interface with on-device personalization, live appearance controls, and zero cloud accounts.

> **Beta notice:** Yakusoku is currently in beta and maintained as a free hobby project with no guarantees of ongoing updates or support. Use the built-in encrypted profile export to back up your data regularly.

## Screenshots

<p align="center">
  <img src="screenshots/01-home-anime.jpeg" width="200" alt="Anime Home" />
  <img src="screenshots/02-home-manga.jpeg" width="200" alt="Manga Home" />
  <img src="screenshots/03-details.jpeg" width="200" alt="Title Details" />
  <img src="screenshots/04-local-profile.jpeg" width="200" alt="Local Encrypted Profile" />
</p>

## Features

- **Unified Anime & Manga Experience:** Switch between Anime and Manga across Home, Explore, Library, Schedule/Updates, and unified History.
- **100% Local-First Privacy:** No cloud accounts, servers, or telemetry. Export and restore your full library, settings, and taste profile anytime using password-protected AES-256-GCM encrypted `.txt` profile files.
- **On-Device Personalization:** Recommendations and taste profiles are computed entirely locally, with per-media controls and reset options.
- **Live Appearance Customization:** Customize accent colors (including Material You Dynamic Color on Android 12+), dark surface themes, corner roundness, and motion preferences live in Settings.
- **Built-in Updater:** Checks GitHub Releases directly and downloads the matching APK for your device architecture.
- **Side-by-Side Install:** Uses its own package ID (`app.yakusoku`), so it can be installed alongside Aniyomi without conflicts.
- **Extension Compatible:** Supports standard Aniyomi anime and manga extension repositories.

## Installation

1. Download the latest APK from **[GitHub Releases](https://github.com/WonderLost657/yakusoku/releases/latest)**:
   - Choose **`arm64-v8a`** for most modern Android phones, or **`universal`** if you're unsure.
2. Install the APK on Android 8.0 (API 26) or newer.
   - Because Yakusoku is distributed outside the Google Play Store, Play Protect may show an *"unknown app"* prompt on first install—tap **Scan app** to verify the signed release APK.
3. **Obtainium:** You can also track and update Yakusoku automatically via [Obtainium](https://github.com/ImranR98/Obtainium) using `https://github.com/WonderLost657/yakusoku`.

## Building from Source

Requirements: **JDK 17**, **Android SDK (`compileSdk 36`)**, and **Android NDK `27.1.12297006`**. No Firebase or external API keys are required.

```bash
# Debug build
./gradlew :app:assembleDebug

# Release build (unsigned unless local signing properties are configured)
./gradlew :app:assembleRelease
```

To sign local release builds, add `YAKUSOKU_KEYSTORE_PATH`, `YAKUSOKU_KEYSTORE_PASSWORD`, `YAKUSOKU_KEY_ALIAS`, and `YAKUSOKU_KEY_PASSWORD` to your local `local.properties` (gitignored).

## Disclaimer

Yakusoku does not host, bundle, or provide any anime, manga, or media content. Users are solely responsible for any third-party extensions or local files they choose to use with the app.

## Credits

Built on the foundation of **[Aniyomi](https://github.com/aniyomiapp/aniyomi)** and its developers, along with **[Mihon](https://github.com/mihonapp/mihon)** and Tachiyomi.

## License

Licensed under the [Apache License 2.0](LICENSE).