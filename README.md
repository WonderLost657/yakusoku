<div align="center">

<img src="./.github/assets/logo.png" alt="Yakusoku Logo" width="96"/>

# Yakusoku (約束)

### Unified Anime & Manga for Android — Local-First, Private by Design

[![License: Apache-2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg?style=flat-square)](/LICENSE)
[![Android: 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84.svg?style=flat-square&logo=android&logoColor=white)](#requirements)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.x-7F52FF.svg?style=flat-square&logo=kotlin&logoColor=white)](#build-from-source)
[![GitHub](https://img.shields.io/badge/GitHub-WonderLost657%2Fyakusoku-181717.svg?style=flat-square&logo=github&logoColor=white)](https://github.com/WonderLost657/yakusoku)

**Yakusoku** is an open-source, local-first anime and manga app for Android. It combines AniList-powered discovery, a unified library for both anime and manga, a fully customizable appearance, and a built-in GitHub Releases updater — with no accounts, no cloud backend, and no telemetry.

</div>

---

## Why Yakusoku

- **100% local-first & private**: Everything lives on your device. There are no cloud accounts, no Firebase, no Supabase, and no telemetry. Your library, progress, taste profiles, and settings are never auto-uploaded anywhere.
- **Portable encrypted profile transfer**: Export and import your library, watch/read progress, taste profiles, and settings as a portable `.txt` backup, encrypted end-to-end with AES-256-GCM (PBKDF2-SHA256 key derivation with tamper protection) — move between devices without any server in between.
- **Unified Anime & Manga**: One app for both mediums, sharing a consistent Home, Explore, Search, Library, Updates, History, and Statistics experience.
- **Built-in updater**: Yakusoku checks GitHub Releases automatically and offers in-app APK updates directly from [`WonderLost657/yakusoku`](https://github.com/WonderLost657/yakusoku).

---

## Features

### Unified Anime & Manga Experience

- **AniList-powered discovery**: Home, Explore, Search, Library, Updates, History, and Statistics all draw on AniList metadata for rich anime and manga information.
- **Personalization**: Tell Yakusoku your streaming preference — **Sub**, **Dub**, or **No preference** — and recommendations adapt to how you watch. Taste profiling stays local to your device.
- **Extension Hub (Add tab)**: Browse, install, and manage extensions from a dedicated Extension Hub. Yakusoku supports full Aniyomi extension compatibility, so existing Aniyomi extensions work out of the box.
- **Side-by-side install (`app.yakusoku`)**: Yakusoku uses its own application ID (`app.yakusoku`) and can coexist with Aniyomi and other forks on the same device.
- **Watch and read progress**: Track anime episodes and manga chapters in one library, with history and statistics to keep an eye on your habits.

### Live Appearance Customization

- **Accent palettes**: Choose from curated accents — Gold, Crimson, Sakura, Emerald, Cobalt, and Silver — or enable **Material You** dynamic color to follow your system wallpaper.
- **Surface styles**: Switch between **Obsidian**, **AMOLED Pure Black**, and **Midnight Slate** surfaces to match your display and battery preferences.
- **Corner curve presets**: Pick **Soft**, **Balanced**, or **Sharp** corner radii to reshape cards, posters, buttons, and containers across the app.
- **Motion controls**: Choose **Fluid** or **Reduced** motion, layered with your system's reduced-motion setting.

### Built-in GitHub Releases Updater

- Automatic release checks against [`WonderLost657/yakusoku`](https://github.com/WonderLost657/yakusoku).
- In-app APK updates with download and install flow, plus release notes rendered in-app.
- Respects skipped versions and manual/forced update checks.

---

## Requirements

- Android 8.0 (API 26) or newer
- Internet access for AniList metadata and streaming/reading sources (extension content is fetched from the sources you add)

---

## Build from Source

### Prerequisites

- **JDK 17** (required)
- Android SDK with the platform/build tools expected by the project

### Clone and Build

```bash
git clone https://github.com/WonderLost657/yakusoku.git
cd yakusoku

# Debug APK
./gradlew :app:assembleDebug

# Preview APK
./gradlew :app:assemblePreview
```

Outputs are written under `app/build/outputs/apk/`.

> **Zero external keys required:** Yakusoku builds without any API keys and without a `google-services.json` file. There is no Firebase or Supabase configuration to provide — clone, build, and install.

---

## Privacy

Yakusoku is built to keep your data yours:

- No sign-up, no accounts, no cloud sync backend.
- No Firebase, no Supabase, no analytics or telemetry SDKs.
- Local SQLDelight database storage for library, history, and progress.
- Optional encrypted `.txt` profile export/import (AES-256-GCM + PBKDF2-SHA256) for device-to-device migration.
- The only network calls are the ones required for features you use: AniList metadata, the extension/content sources you configure, and GitHub Releases for update checks.

---

## Disclaimer

- Yakusoku does **not** host, store, or distribute any anime, manga, or other copyrighted content.
- Yakusoku does **not** provide or bundle any content sources; any extensions or sources you install are third-party components that you choose to use.
- All metadata is provided by third-party services such as AniList. Content accessed through third-party sources is the sole responsibility of the user and must comply with the laws of your jurisdiction.
- This project is not affiliated with, endorsed by, or sponsored by AniList, Aniyomi, Mihon, or Tachiyomi.

---

## Credits & License

Yakusoku is licensed under the **Apache License 2.0** (see [`LICENSE`](/LICENSE)).

It builds on the work of the open-source community and is grateful to:

- **[Aniyomi](https://github.com/aniyomiorg/aniyomi)** — anime support, extensions, and playback architecture
- **[Mihon](https://github.com/mihonapp/mihon)** (formerly **[Tachiyomi](https://github.com/tachiyomiorg/tachiyomi)**) — manga reader, library, and extension ecosystem

```text
Copyright © 2026 Yakusoku Contributors
Copyright © 2024 Mihon Open Source Project
Copyright © 2024 Aniyomi Open Source Project
Copyright © 2015 Javier Tomás

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```
