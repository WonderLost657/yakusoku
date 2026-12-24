<p align="center">
  <img src="app/src/main/ic_launcher-playstore.png" width="112" alt="Yakusoku logo" />
</p>

<h1 align="center">Yakusoku</h1>

<p align="center">
  <strong>Yakusoku</strong> is a free, open-source, local-first Android app for anime and manga built on <a href="https://github.com/aniyomiapp/aniyomi">Aniyomi</a>, featuring <strong>YTIE</strong> (a custom on-device taste intelligence engine across Anime and Manga) and password-protected AES-256-GCM encrypted local profiles.
</p>

<p align="center">
  <a href="https://getyakusoku.vercel.app/"><img src="https://img.shields.io/badge/Official%20Website-getyakusoku.vercel.app-D4AF6A?style=for-the-badge&logo=vercel&logoColor=white" alt="Official Website" /></a>
  <a href="https://github.com/WonderLost657/yakusoku/releases/latest"><img src="https://img.shields.io/github/v/release/WonderLost657/yakusoku?label=beta&color=D4AF6A&style=for-the-badge" alt="Latest Beta Release" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/github/license/WonderLost657/yakusoku?color=2A2E37&style=for-the-badge" alt="Apache 2.0 License" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+" />
</p>

<p align="center">
  <strong><a href="https://getyakusoku.vercel.app/">Official Website</a> · <a href="https://github.com/WonderLost657/yakusoku/releases/latest">Download Latest Beta APK</a></strong>
</p>

---

## About

**Yakusoku** is a personal hobby and learning project built on top of [Aniyomi](https://github.com/aniyomiapp/aniyomi). It brings anime and manga together under a unified interface with on-device personalization, live appearance controls, and zero cloud accounts.

> **Beta notice:** Yakusoku is currently in beta and maintained as a free hobby project with no guarantees of ongoing updates or support. Use the built-in encrypted profile export to back up your data regularly.

## Screenshots

<table align="center">
  <tr>
    <td align="center"><img src="screenshots/01-home-anime.jpeg" width="180" alt="Anime Home" /><br /><sub><strong>Anime Home</strong></sub></td>
    <td align="center"><img src="screenshots/02-home-manga.jpeg" width="180" alt="Manga Home" /><br /><sub><strong>Manga Home</strong></sub></td>
    <td align="center"><img src="screenshots/03-details.jpeg" width="180" alt="Title Details" /><br /><sub><strong>Title Details</strong></sub></td>
    <td align="center"><img src="screenshots/04-local-profile.jpeg" width="180" alt="Local Encrypted Profile" /><br /><sub><strong>Local Encrypted Profile</strong></sub></td>
  </tr>
</table>

## Features

- **Unified Anime & Manga Experience:** Switch between Anime and Manga across Home, Explore, Library, Schedule/Updates, and unified History.
- **YTIE — On-Device Taste Intelligence:** Yakusoku's custom Kotlin-authoritative recommendation engine runs entirely on-device across both **Anime and Manga**. It learns your taste, supports cross-media taste transfer between what you watch and read, and surfaces transparent reasons behind personalized recommendations. YTIE has zero cloud tracking, and search-query text is disabled from storage by default.
- **100% Local-First Privacy:** No cloud accounts, servers, or telemetry. Export and restore your full library, settings, and taste profile anytime with password-protected AES-256-GCM encrypted `.txt` profile files (PBKDF2-SHA256, 310,000 iterations).
- **Live Appearance Customization:** Customize accent colors (including Material You Dynamic Color on Android 12+), dark surface themes, corner roundness, and motion preferences live in Settings.
- **Built-in In-App Updater:** Checks GitHub Releases directly and downloads the matching APK for your device ABI.
- **Side-by-Side Install:** Uses its own package ID (`app.yakusoku`), so it can be installed alongside Aniyomi without conflicts.
- **Extension Compatible:** Supports standard Aniyomi anime and manga extension repositories; no extensions or media are bundled.
- **No Offline Downloads:** Yakusoku does not include offline media downloads.

## Built on Aniyomi — What Yakusoku Adds

Yakusoku is built with gratitude on the open-source foundation of [Aniyomi](https://github.com/aniyomiapp/aniyomi), [Mihon](https://github.com/mihonapp/mihon), and **Tachiyomi**. The table below outlines what Yakusoku adds alongside stock Aniyomi.

| Area | Yakusoku | Stock Aniyomi |
| --- | --- | --- |
| **Recommendations** | Custom **YTIE** on-device Kotlin engine across Anime & Manga (cross-media transfer + reasons) | Catalog & source browsing |
| **Local Profiles** | AES-256-GCM encrypted `.txt` profile export/import (PBKDF2-SHA256, 310k iterations) + `.tachibk` compatibility | Standard `.tachibk` backups |
| **Anime & Manga UX** | Unified navigation, stats, and history across both media | Separate traditional layouts |
| **Appearance** | Live accent & dark surface customization (6 accents × 3 dark surfaces) | Standard Material themes |
| **Coexistence** | Separate `app.yakusoku` package ID (installs side-by-side) | Standard Aniyomi package ID |
| **Offline Downloads** | Intentionally removed (online streaming/reading only) | Built-in offline downloader |

## Installation

1. Download the latest APK from **[GitHub Releases](https://github.com/WonderLost657/yakusoku/releases/latest)**:
   - Choose **`arm64-v8a`** for most modern Android phones, or **`universal`** if you're unsure.
2. Install the APK on Android 8.0 (API 26) or newer.
   - Because Yakusoku is distributed outside the Google Play Store, Play Protect may show an *"unknown app"* prompt on first install—tap **Scan app** to verify the signed release APK.

Optionally, you can also track releases via [Obtainium](https://github.com/ImranR98/Obtainium) using this repository URL.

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

Yakusoku does not host, bundle, or provide any anime, manga, or media content, and it does not include offline downloads. Users are solely responsible for any third-party extensions or local files they choose to use with the app.

## FAQ

**How does YTIE personalize recommendations without an account?**

YTIE is a Kotlin-authoritative on-device engine spanning Anime and Manga, learning your taste with cross-media taste transfer and transparent reasons behind recommendations. It has zero cloud tracking, and search-query text is disabled from storage by default.

**Does Yakusoku require an account or send telemetry?**

No. Yakusoku is 100% local-first with zero cloud accounts, Firebase, or analytics; backups are local password-protected AES-256-GCM `.txt` files.

**Can I install Yakusoku alongside Aniyomi or Mihon?**

Yes. Yakusoku uses the separate `app.yakusoku` package ID, so it installs side-by-side without overwriting Aniyomi, Mihon, or other existing apps.

**Does Yakusoku include media, extensions, or offline downloads?**

No. Yakusoku is an open-source beta hobby project with no bundled media or extension repositories, and offline downloads are intentionally removed.

## Credits

Yakusoku is an independent hobby project built on the open-source foundation of **[Aniyomi](https://github.com/aniyomiapp/aniyomi)**. It also builds on the work of **[Mihon](https://github.com/mihonapp/mihon)** and **Tachiyomi**. Our thanks to the upstream developers and contributors whose work—distributed under the [Apache License 2.0](LICENSE)—made this project possible.

## License

Licensed under the [Apache License 2.0](LICENSE).