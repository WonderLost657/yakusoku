<div align="center">

<img src="./.github/assets/logo.png" alt="Yakusoku Logo" width="96"/>

# Yakusoku (約束)

### A Cinematic Anime Streaming & Discovery Experience for Android

[![License: Apache-2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg?style=flat-square)](/LICENSE)
[![Android: 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84.svg?style=flat-square&logo=android&logoColor=white)](#requirements)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.x-7F52FF.svg?style=flat-square&logo=kotlin&logoColor=white)](#tech-stack)
[![FastAPI](https://img.shields.io/badge/FastAPI-Python_3.12%2B-009688.svg?style=flat-square&logo=fastapi&logoColor=white)](#backend--recommendation-engine)
[![Supabase](https://img.shields.io/badge/Supabase-Auth_%26_PostgreSQL-3ECF8E.svg?style=flat-square&logo=supabase&logoColor=white)](#cloud--database)

**Yakusoku** combines native streaming performance, rich metadata tracking, an intelligent recommendation engine, and a fluid, cinematic Material3 design.

</div>

---

## Highlights

- 🎬 **Cinematic UI/UX**: Custom floating dock navigation, hero spotlight carousels, watermarked ranking rails, tactile ripple feedback, and comprehensive shimmer skeleton loading across Home, Details, Episodes, Search, and Library tabs.
- ⚡ **Native AnimeKai Playback Engine**: Native Kotlin source implementation delivering episode discovery and fast, reliable stream resolution.
- 📊 **AniList & Kitsu Integration**: Automated watch progress synchronization, tracking status updates, seasonal air schedules, and detailed metadata enrichment.
- 🧠 **Personalized Recommendation Engine**: Powered by an asynchronous Python FastAPI service with taste profiling, NDCG-optimized candidate ranking, and MMR diversity backfill with strict franchise grouping (zero duplicate seasons in Top-K).
- 🎥 **Hardware-Accelerated MPV Player**: Built-in video player featuring anime-specific skip intro/outro dialogs, gesture controls, subtitle styling, and audio track switching.
- 💾 **Offline-First & Multi-Device Sync**: SQLDelight local database caching for seamless offline usage, paired with Supabase Auth and Row Level Security (RLS) PostgreSQL sync for bookmarks and watch history.
- 🛡️ **Hardened Performance & Security**: Coil 3 image caching pipeline (25% heap memory + 150MB disk cache), OkHttp bounded exponential backoff with jitter, strict Supabase JWT claims verification (`sub`, `aud`, `iss`, `exp`), and cleartext traffic disabled in release builds.

---

## Architectural Boundaries

Yakusoku enforces clear boundaries between client, services, and backend components:

| Responsibility | Owner |
| :--- | :--- |
| **Playback Identity & Stream URLs** | **AnimeKai** (Native Kotlin source) |
| **Metadata Enrichment** | **Kitsu** |
| **Anime Tracking & Sync** | **AniList** |
| **Recommendation Scoring & Ranking** | **Python FastAPI Service** |
| **Presentation, Local Storage & UI** | **Android Client** (Jetpack Compose + SQLDelight) |
| **Privileged Business Logic & Sync** | **FastAPI Backend** |
| **Hosted Identity & Cloud User Data** | **Supabase** (PostgreSQL + Row-Level Security) |

---

## Tech Stack

### Android Client
- **Language**: Kotlin 2.x
- **UI Framework**: Jetpack Compose, Material3, Voyager navigation
- **Video Playback**: MPV (hardware accelerated via libmpv)
- **Local Persistence**: SQLDelight
- **Image Pipeline**: Coil 3 (memory + disk caching)
- **Networking**: OkHttp 5, Kotlinx Serialization, custom bounded retry interceptor with jitter

### Backend & Recommendation Service
- **Framework**: FastAPI (Python 3.12+)
- **Database ORM**: SQLAlchemy (Asyncio) + PostgreSQL
- **Algorithms**: Content-based filtering, taste profiling, NDCG@K ranking, MMR diversity
- **Security**: Supabase GoTrue JWT claims verification, PostgreSQL-backed distributed rate limiting
- **Observability**: Health & readiness probes (`/health/live`, `/health/ready`), structured JSON request logging with timing headers

---

## Getting Started

### Android Client Build

**Requirements**:
- Android Studio Ladybug / Meerkat or newer
- JDK 17 or higher
- Android SDK 35 (min SDK 26 / Android 8.0)

```bash
# Clone the repository
git clone https://github.com/BhaswatPritamKalita215/yakusoku.git
cd yakusoku

# Run unit tests
./gradlew :domain:testDebugUnitTest :app:testDebugUnitTest

# Assemble debug APK
./gradlew assembleDebug
```
The output APKs will be located at `app/build/outputs/apk/debug/`.

---

### Backend Recommendation Service Setup

**Requirements**:
- Python 3.12+
- PostgreSQL or Supabase instance

```bash
cd backend

# Create and activate virtual environment
python3 -m venv .venv
source .venv/bin/activate

# Install dependencies
pip install -r requirements.txt

# Configure environment variables
cp .env.example .env
# Edit .env with your Supabase / PostgreSQL credentials

# Run tests
pytest tests/

# Launch development server
uvicorn app.main:app --host 0.0.0.0 --port 8000 --reload
```

---

### Database Migrations

Reversible PostgreSQL migrations for query performance indexes and Supabase Row Level Security (RLS) are located in `supabase/migrations/`:

```bash
# Apply Milestone 20 security and index migrations via Supabase CLI or SQL editor:
supabase db push
# or execute supabase/migrations/20261103_m20_security_and_indexes.sql
```

---

## License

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
