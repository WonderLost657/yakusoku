<div align="center">

<img src="./.github/assets/logo.png" alt="Yakusoku Logo" width="96"/>

# Yakusoku (約束)

### A Cinematic Anime Streaming, Discovery & Franchise Experience for Android

[![License: Apache-2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg?style=flat-square)](/LICENSE)
[![Android: 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84.svg?style=flat-square&logo=android&logoColor=white)](#requirements)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.x-7F52FF.svg?style=flat-square&logo=kotlin&logoColor=white)](#tech-stack)
[![FastAPI](https://img.shields.io/badge/FastAPI-Python_3.12%2B-009688.svg?style=flat-square&logo=fastapi&logoColor=white)](#backend--bff-service)
[![Supabase](https://img.shields.io/badge/Supabase-Auth_%26_PostgreSQL-3ECF8E.svg?style=flat-square&logo=supabase&logoColor=white)](#cloud--database)

**Yakusoku** combines high-performance native streaming, deterministic franchise graph ordering, instant season switching, an intelligent recommendation engine, and a fluid, cinematic Material3 design.

</div>

---

## Highlights

- 🎬 **Cinematic UI/UX & Hero Artwork**: Dynamic landscape banners and portrait backdrop compositions (`HeroArtwork`) with calibrated scrims, floating dock navigation, hero spotlight carousels, watermarked ranking rails, tactile feedback, and comprehensive shimmer skeletons across Home, Details, Schedule, Search, and Library.
- 🔄 **Deterministic Franchise Engine & Instant Season Switching**:
  - **Topological Graph Ordering**: Directed graph traversal with cycle/contradiction detection and deterministic Kahn's algorithm ordering (`FranchiseGraphOrdering`).
  - **Instant Tap-Time Preparation**: Parallel franchise graph discovery and metadata matching initiated immediately at card tap time.
  - **Bounded Prewarming**: Background prewarming queue with bounded concurrency (3 metadata, 2 provider operations) that preheats season mappings in prioritized order (Selected $\rightarrow$ Adjacent $\rightarrow$ Mainline $\rightarrow$ Specials) and yields cleanly on user interaction.
  - **In-Place Season Switching**: Instant transition between seasons and split-cours (`SeasonSwitchCoordinator`) with automated offset calculation, combined catalog projection, and safe manual fallback.
- ⚡ **Native Streaming Engine**: Native Kotlin source implementation delivering rapid episode discovery, resilient stream resolution, and rate-limit-conscious pagination.
- 📊 **AniList & Kitsu Integration**: Automated watch progress synchronization, status updates, airing countdowns, and rich metadata enrichment with high-confidence title/year matching (`AnilistMatchingHelper`).
- 🧠 **Recommendation Engine & BFF Service**: Asynchronous Python FastAPI backend providing mobile BFF endpoints, taste profiling, NDCG-optimized candidate ranking, and MMR diversity backfill with strict franchise grouping.
- 🌐 **Shared Core (`yakusoku_core`)**: Cross-language vertical slice providing exact behavioral parity between Android Kotlin domain modules and Python backend crawler services for title normalization, decoration stripping, and graph ordering.
- 🎥 **Hardware-Accelerated MPV Player**: Integrated player featuring anime-specific skip intro/outro dialogs, gesture controls, subtitle styling, and audio track switching.
- 💾 **Offline-First & Multi-Device Sync**: SQLDelight local database caching for offline playback and library management, paired with Supabase Auth and Row Level Security (RLS) PostgreSQL sync for bookmarks and watch history.
- 🛡️ **Hardened Performance & Security**: Coil 3 image caching pipeline (memory + disk cache), OkHttp bounded exponential backoff with jitter, strict Supabase GoTrue JWT claims verification, and zero cleartext traffic in release builds.

---

## Architectural Boundaries

Yakusoku enforces clear boundaries between client, services, and backend components:

| Responsibility | Component | Implementation |
| :--- | :--- | :--- |
| **Presentation, UI & Interaction** | Android Client | Jetpack Compose, Material3, Voyager navigation |
| **Franchise Graph & Season Switching** | Mobile Domain & UI | `TitleBasedFranchiseEngine`, `SeasonSwitchCoordinator`, `SeasonProviderResolver` |
| **Shared Portable Core** | `yakusoku_core` | Pure Python package (`packages/yakusoku_core/`, `backend/app/yakusoku_core/`) |
| **Playback & Video Decoding** | Android Client | MPV (hardware accelerated via libmpv) |
| **Streaming Sources & Catalog Discovery** | Android Client / Backend | Native Kotlin HTTP sources (`AnimeKai`) & Python crawler engine |
| **Metadata & Airing Schedules** | External APIs | AniList GraphQL API & Kitsu |
| **Backend-For-Frontend (BFF) & Recommendations** | Backend Service | FastAPI, SQLAlchemy (Asyncio), Redis/PostgreSQL caching |
| **User Identity & Cloud State Sync** | Cloud Services | Supabase Auth (GoTrue) & PostgreSQL (Row Level Security) |

---

## Tech Stack

### Android Client
- **Language**: Kotlin 2.x
- **UI Framework**: Jetpack Compose, Material3, Voyager navigation
- **Video Playback**: MPV (hardware accelerated via libmpv)
- **Local Persistence**: SQLDelight
- **Image Pipeline**: Coil 3 (memory + disk caching)
- **Networking**: OkHttp 5, Kotlinx Serialization, custom bounded retry interceptor with jitter
- **Testing**: JUnit 5, MockK, Robolectric, Kotest assertions (1,000+ unit tests)

### Backend & Recommendation Service
- **Framework**: FastAPI (Python 3.12+)
- **Database ORM**: SQLAlchemy (Asyncio) + Alembic migrations
- **Shared Algorithms**: `yakusoku_core` (title normalization, graph ordering, candidate scoring)
- **Algorithms**: Content-based filtering, taste profiling, NDCG@K ranking, MMR diversity
- **Security**: Supabase GoTrue JWT claims verification, PostgreSQL-backed distributed rate limiting
- **Observability**: Health & readiness probes (`/health/live`, `/health/ready`), structured JSON request logging

---

## Repository Structure

```
yakusoku-repo/
├── app/                  # Android application module (Compose UI, ViewModels, MPV Player)
├── domain/               # Core domain models, franchise engine, and business logic
├── source-api/           # Anime source and metadata provider interfaces
├── backend/              # Python FastAPI backend, crawler, and recommendation engine
│   ├── app/
│   │   ├── api/          # BFF and mobile endpoints
│   │   ├── crawler/      # Provider discovery and entity identity resolution
│   │   ├── recommendations/ # Taste profiling and ranking engines
│   │   └── yakusoku_core/   # Shared portable core algorithms
│   └── tests/            # Pytest test suite (including cross-language parity tests)
├── packages/
│   └── yakusoku_core/    # Standalone shared Python core package
└── supabase/             # Database migrations, RLS policies, and index definitions
```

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

# Run Android unit and regression tests
./gradlew testDebugUnitTest

# Assemble debug APK
./gradlew assembleDebug
```
The output APKs will be located at `app/build/outputs/apk/debug/`.

---

### Backend Service Setup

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

# Run backend unit tests and cross-language parity suite
pytest tests/

# Launch development server
uvicorn app.main:app --host 0.0.0.0 --port 8000 --reload
```

---

### Database Migrations

Reversible PostgreSQL migrations for query performance indexes and Supabase Row Level Security (RLS) are located in `supabase/migrations/`:

```bash
# Apply migrations via Supabase CLI:
supabase db push
# or execute SQL migrations in supabase/migrations/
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
