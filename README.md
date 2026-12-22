<div align="center">

<p align="center"><img src="app/src/main/ic_launcher-playstore.png" width="112" alt="Yakusoku" /></p>

# Yakusoku

**A private, local-first anime and manga app for Android, based on [Aniyomi](https://github.com/aniyomiorg/aniyomi).**

[![License: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-F5F4F0.svg)](LICENSE)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-121317.svg)](#installation)
[![Release](https://img.shields.io/github/v/release/WonderLost657/yakusoku?include_prereleases&color=121317)](https://github.com/WonderLost657/yakusoku/releases)

</div>

---

## About This Project

Yakusoku is a personal hobby and learning project built to explore Android architecture, UI design, and on-device personalization. It is completely free, open-source, and has no monetization or cloud backend.

Bug reports, ideas, forks, and pull requests are always welcome—just note that because this is a hobby project, there is no guarantee of ongoing maintenance or fixed release schedules. You are completely free to fork, modify, redistribute, or build your own app from this code under the [Apache License 2.0](LICENSE).

---

## What's Inside

- **Anime & Manga in One Place** — Unified Home, Explore, Search, Library, Updates, History, and Statistics across both anime and manga, backed by AniList metadata.
- **Aniyomi Extension Support** — Works with standard Aniyomi anime and manga extensions and installs **side-by-side alongside Aniyomi** (`app.yakusoku`) without conflicts.
- **100% Local & Private** — No cloud accounts, no sign-ins, and no tracking. Your library, progress, taste profile, and settings stay strictly on your device.
- **Encrypted Profile Transfer** — Export your entire profile (library, watch/read progress, taste profile, and settings) into a single **AES-256-GCM encrypted `.txt` file** and import it on a new phone or fresh install.
- **On-Device Personalization** — Local recommendations tailored to what you watch, read, like, and dislike—plus preferred `Sub` / `Dub` stream prioritization—all toggleable anytime in Personalization.
- **Customizable Appearance** — Live accent colors (including Material You dynamic color on Android 12+), Obsidian / AMOLED Pure Black / Midnight Slate themes, adjustable corner curves, and reduced-motion support.
- **Built-in Update Checks** — Automatically checks [GitHub Releases](https://github.com/WonderLost657/yakusoku/releases) and lets you update directly inside the app.

---

## Installation

- **Requires:** Android 8.0 (API 26) or higher.
- Download the latest APK from [GitHub Releases](https://github.com/WonderLost657/yakusoku/releases) (choose `arm64-v8a` for most modern phones, or `universal`).

### Building from Source

Requires **JDK 17** and the Android SDK. No API keys or `google-services.json` are needed.

```bash
git clone https://github.com/WonderLost657/yakusoku.git
cd yakusoku
./gradlew :app:assemblePreview
```

---

## Disclaimer

Yakusoku does **not** host, provide, or distribute any anime, manga, or copyrighted media. It is an open-source reader, media player, and discovery client that connects to public metadata services (such as AniList) and third-party extensions chosen and installed by the user. Users are solely responsible for complying with their local laws and the terms of any third-party services they use.

---

## Credits & License

Yakusoku is **based on [Aniyomi](https://github.com/aniyomiorg/aniyomi)** and retains core parts of its architecture and extension ecosystem. Huge thanks to the **Aniyomi developers**, as well as the teams behind **[Mihon](https://github.com/mihonapp/mihon)** and **Tachiyomi**, whose open-source work made this project possible.

Licensed under the **Apache License 2.0**. See [LICENSE](LICENSE) for full details.
