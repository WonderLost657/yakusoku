# Yakusoku Cloud Synchronization Architecture & Design (Milestone 11D / 11D.1 Finalized)

## Executive Summary

Yakusoku requires a robust, local-first cloud synchronization architecture enabling users to seamlessly synchronize their anime library, watch progress, episode bookmarks, categories, tracker associations, and user preferences across multiple Android devices (phones, tablets, Android TV, emulators).

This document establishes the finalized, production-grade architectural specification refined under Milestone 11D.1. It details the data ownership boundaries, schema definitions, generation-aware conflict-resolution algorithms, namespace-aware metadata merging, device identity lifecycle, safe tombstone compaction, RESTful API contracts, and Android integration patterns required for Milestone 11E implementation.

**Guiding Principles:**
1. **Local-First & Offline-Ready**: The Android application operates directly against its local SQLite database (`SQLDelight`). Offline library browsing, episode playback, and progress updates are never blocked or degraded by network latency or backend unavailability.
2. **Monotonic Server Sequences & Compaction Watermarks**: Ordering and causality are established using server-assigned monotonic sequence numbers (`server_version`) per user. A dynamic compaction watermark (`min_retained_version`) prevents zombie resurrection.
3. **Generation-Aware Progress Merging**: Watch progress uses viewing generations (`progress_generation`), enabling seamless intentional rewatches and explicit progress resets without risk of stale offline overwrites.
4. **Namespace-Aware Metadata Merging**: `Anime.memo` and `Episode.memo` support isolated dot-namespaces (`yakusoku.*`, `anidb.*`, `user.*`) with recursive deep merging and explicit key deletions.
5. **Isolated Schema Security**: All backend synchronization tables reside within a dedicated PostgreSQL schema (`yakusoku_sync`), completely isolated from Supabase PostgREST roles (`anon`, `authenticated`), accessible exclusively through the FastAPI backend.
6. **No New Heavy Android Dependencies**: Uses the existing `androidx.work:work-runtime-ktx` (WorkManager), `SQLDelight`, `OkHttp`, and `kotlinx.serialization` stacks already present in the codebase.

---

## 1. Existing Architecture Inspection

### 1.1 Android Client Architecture
Yakusoku's Android client is structured into modular layers:
- **`domain`**: Pure Kotlin business models and use cases (`Anime`, `Episode`, `Category`, `AnimeHistory`, `AnimeTrack`).
- **`data`**: SQLite persistence via SQLDelight (`animes.sq`, `episodes.sq`, `categories.sq`, `animehistory.sq`, `anime_sync.sq`, `custom_buttons.sq`).
- **Change Tracking**: Existing SQLite triggers already monitor key mutations:
  - `update_last_modified_at_animes` and `update_anime_version` in `animes.sq`.
  - `update_last_modified_at_episodes` and `update_episode_and_anime_version` in `episodes.sq`.
  - Both tables feature `version INTEGER NOT NULL DEFAULT 0`, `is_syncing INTEGER NOT NULL DEFAULT 0`, and `last_modified_at INTEGER NOT NULL DEFAULT 0`.
- **Preference Storage**: `PreferenceStore` backed by `SharedPreferencesDataStore`, segregating public preferences, private preferences (`__PRIVATE_*`), and transient runtime app state (`__APP_STATE_*`).
- **Authentication**: `AuthManager` with Android Keystore AES-GCM token storage and `AuthInterceptor` providing automated JWT attachment and refresh rotation.
- **Background Execution**: `WorkManager` is already implemented for `BackupCreateJob`, `AnimeLibraryUpdateJob`, and `DelayedAnimeTrackingUpdateJob`.

### 1.2 Backend Infrastructure
- **Stack**: Python 3.12, FastAPI, SQLAlchemy 2.0 (async), Alembic, asyncpg, Pydantic v2.
- **Database**: Supabase-hosted PostgreSQL with dedicated schema isolation.
  - Authentication tables (`users`, `user_sessions`, `rate_limit_buckets`) reside in `yakusoku_auth`.
  - All direct access from PostgREST roles (`anon`, `authenticated`) is revoked.
- **Authentication Handshake**: JWT access tokens (15-minute TTL, signed with HS256/EdDSA, containing `sub` user UUID and `sid` session UUID) paired with single-use opaque refresh tokens with a 10-second concurrency grace period.

```mermaid
flowchart TD
    subgraph AndroidDevice ["Android Client (Local-First)"]
        UI["Compose UI / Player"]
        DB[("Local SQLite (SQLDelight)")]
        SyncCoord["Sync Coordinator"]
        ChangeLog["Pending Mutation Queue"]
        WorkMgr["WorkManager (SyncWorker)"]
        AuthInt["AuthInterceptor (JWT)"]
    end

    subgraph BackendGateway ["Yakusoku Backend (FastAPI)"]
        API["/api/v1/sync/* Endpoints"]
        AuthDep["Session & User Auth Validator"]
        SyncService["Sync Engine & Conflict Resolver"]
    end

    subgraph SupabaseDB ["Supabase PostgreSQL"]
        AuthSchema[("yakusoku_auth Schema")]
        SyncSchema[("yakusoku_sync Schema")]
    end

    UI -->|Reads / Writes| DB
    DB -.->|Triggers| ChangeLog
    SyncCoord -->|Triggers| WorkMgr
    WorkMgr -->|Executes| AuthInt
    AuthInt -->|HTTPS + Bearer JWT| API
    API --> AuthDep
    AuthDep -->|Verify Session| AuthSchema
    API --> SyncService
    SyncService -->|Transactional Monotonic Sync| SyncSchema
```

---

## 2. Synchronization Scope Audit

Not all database entities represent user-owned state. Catalog metadata from extensions and device-specific hardware preferences must remain local.

| Entity / Table | Natural Global Key | Ownership Model | Suitable for Sync | Direction | Excluded / Transient Attributes | Compatibility & Migration Concerns |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **Anime Library** (`animes`) | `(source, url)` | User library entry (`favorite = 1`) | **Yes** | Bidirectional | `_id` (local PK), `cover_last_modified`, `background_last_modified`, `next_update`, `calculate_interval`, `is_syncing` | Extension source ID must exist or fallback to placeholder on second device. |
| **Categories** (`categories`) | `name` (custom categories) | User-created organization | **Yes** | Bidirectional | `_id` (local PK), `_id = 0` (system uncategorized category) | System category `_id = 0` must never sync or be deleted. |
| **Anime-Category Mappings** (`animes_categories`) | `(anime_source, anime_url, category_name)` | User assignment | **Yes** | Bidirectional | Local auto-increment `_id` | Must resolve local foreign keys dynamically on each device. |
| **Episodes & Watch Progress** (`episodes`) | `(anime_source, anime_url, episode_url)` | User watch progress & bookmarks | **Yes** | Bidirectional | `_id`, `anime_id`, `date_fetch`, `is_syncing` | Generation-aware merge for `seen` and `last_second_seen`. |
| **Watch History** (`animehistory`) | `(anime_source, anime_url, episode_url)` | User timeline | **Yes** | Bidirectional | `_id`, `episode_id` | Map to episode natural key; max `last_seen` timestamp wins. |
| **Anime Trackers** (`anime_sync`) | `(anime_source, anime_url, tracker_id)` | Tracker links (MAL, AniList) | **Yes** | Bidirectional | Local PK `_id`, tracker credentials (stored in secure prefs) | Syncs metadata and binding; tracker auth tokens remain in local Keystore. |
| **Custom Buttons** (`custom_buttons`) | `name` | User-defined mpv scripts/shortcuts | **Yes** | Bidirectional | Local PK `_id` | Pre-installed defaults (e.g. skip intro) must not be duplicated. |
| **User Annotations** (`memo`) | Property of Anime / Episode | User personal notes & metadata | **Yes** | Bidirectional | None | Merged with namespace-aware deep merge and explicit key deletions. |
| **General Playback Preferences** | Preference key string | User playback intent | **Yes** | Bidirectional | Hardware decoders, audio output channels, screen brightness | Only keys without `__PRIVATE_` or `__APP_STATE_` prefixes. |
| **Hardware & Display Config** | N/A | Device-specific config | **No** | Local Only | All hardware acceleration, volume, orientation lock | Phones, tablets, and TVs require distinct hardware configs. |
| **Installed Sources / Catalog** (`animesources`) | `_id` | Extension catalog cache | **No** | Local Only | All catalog rows | Rebuilt automatically by local extension manager. |
| **Anime Relations** (`anime_relations`) | `(anime_id, related_anime_id)` | Ephemeral recommendation graph | **No** | Local Only | All relation rows | Fetched dynamically from metadata providers. |

---

## 3. Synchronization Architecture

### 3.1 Local-First, Monotonic Sequence Sync
Yakusoku utilizes a **Local-First, Sequence-Numbered Monotonic Incremental Synchronization with Per-Device Cursors, Watermarks, and Tombstones**.

#### Core Mechanics:
1. **Server Monotonic Sequence (`server_version`)**:
   - Every user has an atomically incremented counter in `yakusoku_sync.user_sync_sequences`.
   - When a device pushes mutations, the server begins a database transaction, resolves conflicts, commits changes, and increments `current_version`.
   - All modified records in that batch are assigned this new `server_version`.
   - *Rationale*: Client clocks can drift by days or be intentionally misconfigured. Monotonic server sequences provide an infallible total ordering of server-accepted state transitions.
2. **Compaction Watermark (`min_retained_version`)**:
   - The server maintains `min_retained_version` in `yakusoku_sync.user_sync_sequences`.
   - Represents the lowest `server_version` still retained in the database tombstones.
   - If a device's `since_version < min_retained_version`, incremental synchronization is rejected with HTTP 409 `CURSOR_EXPIRED`, forcing a full baseline reconciliation (`POST /sync/reset`) to completely eliminate the zombie resurrection risk.
3. **Per-Device Sync Cursors (`last_sync_server_version`)**:
   - Each registered device stores its last reconciled `last_sync_server_version`.
   - When synchronizing, the device requests server changes where `server_version > last_sync_server_version`.
4. **Atomic Single-Roundtrip Exchange (`POST /api/v1/sync/exchange`)**:
   - Rather than requiring two separate HTTP calls (push then pull), mobile network reliability is maximized using a unified **Exchange Endpoint**.
   - The device submits:
     1. Its current cursor: `since_version`.
     2. Its pending local mutations (creations, updates, tombstones, memo deletions).
     3. An `idempotency_key` (UUIDv4) to guarantee safe retries.
   - The server atomically:
     1. Verifies the device and idempotency.
     2. Validates `since_version >= min_retained_version`.
     3. Applies and merges the client's mutations into the canonical database using generation-aware and namespace-aware conflict resolvers.
     4. Advances the user's `current_version`.
     5. Selects all changes in the database with `server_version > since_version` (excluding changes authored by this batch).
     6. Updates the device cursor record.
     7. Returns the newly assigned `server_version` and the delta change-set in a single HTTP response.
5. **Safe Tombstone Compaction**:
   - Deletions are stored as tombstones (`is_deleted = true`, `deleted_at = NOW()`).
   - The server dynamically calculates the lowest acknowledged cursor among all active devices:
     $$\text{Safe Horizon} = \min_{d \in \mathcal{D}_{\text{active}}} (d.\text{last\_sync\_server\_version})$$
   - Tombstones with `server_version < Safe Horizon` can be safely compacted.
   - Devices inactive for $> 90$ days are marked `is_dormant = true` and excluded from holding back compaction.

```mermaid
sequenceDiagram
    autonumber
    participant App as Android Client (SQLDelight)
    participant Worker as SyncWorker (WorkManager)
    participant API as FastAPI Backend (/sync/exchange)
    participant DB as PostgreSQL (yakusoku_sync)

    Note over App: User watches episode 4 (progress: 100%)
    App->>App: Update local SQLite & mark mutation in pending queue
    App->>Worker: Trigger immediate or opportunistic sync
    Worker->>API: POST /api/v1/sync/exchange (since_version=14, mutations=[...], Idempotency-Key)
    activate API
    API->>DB: Check idempotency & verify device registration
    API->>DB: Verify since_version >= min_retained_version
    API->>DB: Apply mutations with generation-aware conflict resolution
    API->>DB: Increment user_sync_sequences (14 -> 15)
    API->>DB: Query server deltas WHERE server_version > 14
    API->>DB: Update device cursor to 15
    API-->>Worker: HTTP 200 OK (new_version=15, server_deltas=[...])
    deactivate API
    Worker->>App: Begin local SQLite transaction (is_syncing=1)
    Worker->>App: Apply server deltas & clear pending queue
    Worker->>App: Update local cursor to 15
    Note over App: Local triggers ignored during is_syncing=1
```

---

## 4. Conflict Resolution Rules

### 4.1 Watch Progress: Generation-Aware Conflict Resolution

To support intentional rewatches and explicit progress resets without allowing stale offline devices to roll back progress, Yakusoku employs a **Generation-Aware Progress Model**.

#### Progress Record Structure:
- `progress_generation: INTEGER NOT NULL DEFAULT 1`: Monotonically incremented counter representing the viewing cycle.
- `seen: BOOLEAN NOT NULL DEFAULT FALSE`: Completion flag for the current viewing cycle.
- `last_second_seen: BIGINT NOT NULL DEFAULT 0`: Playback position in seconds within the current cycle.
- `total_seconds: BIGINT NOT NULL DEFAULT 0`: Total episode duration.
- `last_seen_at: BIGINT`: Epoch millisecond timestamp of last watch activity.

#### Conflict Resolution Logic:
1. **Cross-Generation Domination**:
   $$\text{Generation}_{\text{client}} > \text{Generation}_{\text{server}} \implies \text{Client completely supersedes Server}$$
   When a user intentionally restarts an episode or explicitly marks it unseen, the client increments `progress_generation`. When synced, the higher generation replaces the server record entirely. Stale completion from the older generation is discarded.
2. **Within-Generation Monotonic Merge**:
   $$\text{Generation}_{\text{client}} == \text{Generation}_{\text{server}}:$$
   - $\text{seen} = \text{Client}.\text{seen} \lor \text{Server}.\text{seen}$
   - $\text{last\_second\_seen} = \max(\text{Client}.\text{last\_second\_seen}, \text{Server}.\text{last\_second\_seen})$
   - $\text{last\_seen\_at} = \max(\text{Client}.\text{last\_seen\_at}, \text{Server}.\text{last\_seen\_at})$
   *(If position difference is $< 5$ seconds, existing server position is preserved to minimize database churn).*
3. **Obsolete Generation Rejection**:
   $$\text{Generation}_{\text{client}} < \text{Generation}_{\text{server}} \implies \text{Reject Client Progress}$$
   If an offline device submits an update from an older generation, the server discards the progress and instructs the client to adopt the server's current generation.

#### Authoritative Conflict Scenarios:

```mermaid
flowchart TD
    Start["Incoming Episode Sync Update"] --> Cmp{"Compare progress_generation"}
    Cmp -->|"Client Gen > Server Gen"| NewGen["Intentional Rewatch / Reset:<br/>Client Record Completely Replaces Server"]
    Cmp -->|"Client Gen < Server Gen"| StaleGen["Obsolete Progress from Prior Cycle:<br/>Reject Client Progress; Adopt Server Record"]
    Cmp -->|"Client Gen == Server Gen"| SameGen["Same Viewing Cycle:<br/>Apply Monotonic Merge<br/>seen = Client.seen OR Server.seen<br/>position = MAX(Client.pos, Server.pos)"]
```

| Scenario | Initial Server State | Incoming Client State | Authoritative Result | Rationale |
| :--- | :--- | :--- | :--- | :--- |
| **1. Standard playback progress** | Gen 1, seen=false, pos=300s | Gen 1, seen=false, pos=900s | **Gen 1, seen=false, pos=900s** | Same generation: `MAX(300, 900) = 900`. |
| **2. Completion vs stale progress** | Gen 1, seen=false, pos=300s | Gen 1, seen=true, pos=1400s | **Gen 1, seen=true, pos=1400s** | Same generation: monotonic OR sets `seen = true`. |
| **3. Intentional rewatch** | Gen 1, seen=true, pos=1400s | Gen 2, seen=false, pos=60s | **Gen 2, seen=false, pos=60s** | `Gen 2 > Gen 1`: User restarted episode. Old completion does not override new rewatch. |
| **4. Explicit progress reset** | Gen 1, seen=true, pos=1400s | Gen 2, seen=false, pos=0s | **Gen 2, seen=false, pos=0s** | `Gen 2 > Gen 1`: User clicked "Mark Unseen". Stale progress is discarded. |
| **5. Concurrent offline rewatches** | Gen 1, seen=true, pos=1400s | Device A: Gen 2, pos=120s<br/>Device B: Gen 2, pos=300s | **Gen 2, seen=false, pos=300s** | Both promoted to Gen 2 independently; within Gen 2, `MAX(120, 300) = 300`. |
| **6. Stale device submits obsolete gen** | Gen 2, seen=false, pos=180s | Device C: Gen 1, pos=900s | **Gen 2, seen=false, pos=180s** | `Gen 1 < Gen 2`: Device C's obsolete update from previous viewing cycle is rejected. |
| **7. Episode completed then reopened** | Gen 1, seen=true, pos=1400s | Gen 1, seen=true, pos=450s | **Gen 1, seen=true, pos=1400s** | Same generation; reopening to review a scene keeps `seen = true`. |

---

### 4.2 Anime.memo & Episode.memo: Namespace-Aware Merging

`Anime.memo` and `Episode.memo` store integration metadata and personal notes. A shallow root-level replace causes silent data corruption.

#### Namespace Architecture:
1. **Namespace Isolation**:
   - `yakusoku.*`: Core application and AniList coordinator (`yakusoku.anilist_id`).
   - `anidb.*`: AniDB source integration (`anidb.id`, `anidb.related_ids`).
   - `user.*`: User-authored notes, tags, and custom metadata.
   - Any unknown namespace prefix is preserved verbatim and passed through unmodified.
2. **Explicit Deletion Protocol**:
   - Mutations specify `deleted_memo_keys: List[str]` in the exchange payload.
   - Distinguishes absent keys from intentional deletions, avoiding `null` value ambiguity.
3. **Recursive Deep Merging**:
   - Nested JSON dictionaries are merged recursively (RFC 7396 semantics) instead of replacing parent objects.
   - For identical scalar keys in the same namespace, Last-Write-Wins based on client modification timestamp applies, with server transaction commit sequence as deterministic tie-breaker.

#### Concrete Merge Examples:

1. **Different Namespaces**:
   - Device A: `{"yakusoku.anilist_id": 269}`
   - Device B: `{"anidb.id": 555}`
   - *Result*: `{"yakusoku.anilist_id": 269, "anidb.id": 555}` (Orthogonal union).
2. **Different Keys in Same Namespace**:
   - Device A: `{"anidb.id": 555}`
   - Device B: `{"anidb.related_ids": ["101", "102"]}`
   - *Result*: `{"anidb.id": 555, "anidb.related_ids": ["101", "102"]}` (Key union).
3. **Same Key in Same Namespace**:
   - Device A at $t_1$: `{"user.rating": 8.5}`
   - Device B at $t_2$ ($t_2 > t_1$): `{"user.rating": 9.0}`
   - *Result*: `{"user.rating": 9.0}` (LWW based on latest authoring timestamp).
4. **Different Nested Properties**:
   - Device A: `{"user.notes": {"summary": "Great episode"}}`
   - Device B: `{"user.notes": {"quote": "Never give up"}}`
   - *Result*: `{"user.notes": {"summary": "Great episode", "quote": "Never give up"}}` (Recursive deep merge).
5. **Key Modification vs Key Deletion**:
   - Device A modifies `"user.notes.tag"` at $t_1$.
   - Device B deletes `"user.notes.tag"` via `deleted_memo_keys` at $t_2$.
   - If $t_2 > t_1$, deletion wins and key is removed. If $t_1 > t_2$, modification wins and key is preserved.

---

### 4.3 General Conflict Resolution Matrix

| Field / Attribute | Strategy | Tie-Breaker |
| :--- | :--- | :--- |
| `Episode.progress_generation` | Higher generation strictly dominates | Server transaction order |
| `Episode.seen` | Monotonic OR (within same generation) | Explicit reset advances generation |
| `Episode.last_second_seen` | Highest non-zero progress (Max within generation) | If diff < 5s, retain server position |
| `Episode.bookmark` | Last-Write-Wins | Higher sequence number |
| `Anime.favorite` | Last-Write-Wins with Tombstone | Server transaction order |
| `Anime.memo` / `Episode.memo` | Namespace-aware recursive deep merge | LWW per conflicting scalar key |
| `Category.name` | Unique per user | Existing record retained |
| `Preferences` | Key-level Last-Write-Wins | Higher sequence number |

---

## 5. Multi-Device Identity & Tombstone Safety

### 5.1 Device Registration & Identification
A device must never be identified by its authentication refresh token or transient network IP.

1. **Installation ID (`device_id`)**:
   - Generated upon first application launch using cryptographically secure `UUIDv4`.
   - Stored in Android Keystore / encrypted storage.
   - Survives application updates, but regenerates upon clean reinstall or application data clearance.
2. **Device Metadata**:
   - `device_name`: Friendly user-visible name, defaulting to Android model (e.g. "Pixel 8 Pro", "Galaxy Tab S9").
   - `device_type`: Enumerated string (`phone`, `tablet`, `tv`, `desktop`, `unknown`).
   - `client_version`: Semantic app version and build number.
   - `is_dormant`: Flagged `true` if device is inactive for $> 90$ days.
3. **Device Lifecycle**:
   - **Registration**: When a user logs in, the app invokes `POST /api/v1/sync/devices/register`.
   - **Revocation**: The user can view active devices via `GET /api/v1/sync/devices` and revoke any device via `DELETE /api/v1/sync/devices/{device_id}`.
   - **Revocation Enforcement**: If a revoked device attempts synchronization, the backend responds with HTTP 403 `DEVICE_REVOKED`. The Android client halts background sync, clears local sync cursors, and informs the user.

```mermaid
stateDiagram-v2
    [*] --> Unregistered: App First Launch (Generate UUIDv4)
    Unregistered --> Active: User Logs In & Registers Device
    Active --> Active: Routine Incremental Sync (/sync/exchange)
    Active --> Dormant: Inactive > 90 Days (Cursor Excluded from Watermark)
    Dormant --> Active: Full Baseline Reconciliation (/sync/reset)
    Active --> Revoked: User Revokes Device in Settings
    Revoked --> [*]: Local Sync State Cleared
```

### 5.2 Safe Tombstone Compaction & Cursor Safety

A fixed tombstone retention period causes zombie records if an offline device reconnects after tombstones are deleted. Yakusoku resolves this via **Compaction Watermarks and Stale Cursor Rejection**:

1. **Compaction Horizon (`min_retained_version`)**:
   - The backend tracks `min_retained_version` in `yakusoku_sync.user_sync_sequences`.
   - All tombstones with `server_version < min_retained_version` can be safely deleted.
2. **Dynamic Minimum Acknowledged Cursor**:
   - Let $\mathcal{D}_{\text{active}}$ be the set of registered, active, non-dormant devices.
   - The compaction task computes:
     $$\text{Safe Horizon} = \min_{d \in \mathcal{D}_{\text{active}}} (d.\text{last\_sync\_server\_version})$$
   - `min_retained_version` only advances up to $\text{Safe Horizon}$. No tombstone is purged that an active device still needs.
3. **Stale Cursor Detection (HTTP 409 `CURSOR_EXPIRED`)**:
   - When a device returns after prolonged offline use and submits `since_version`:
   - If `since_version < min_retained_version`, the server rejects the request with HTTP 409 `CURSOR_EXPIRED`.
4. **Full Baseline Reconciliation (`POST /api/v1/sync/reset`)**:
   - Client requests the full active server catalog.
   - Local records absent from the server that were created before going offline are safely deleted locally (preventing zombie resurrection).
   - Local records created after going offline are uploaded.
   - Device cursor is advanced to `current_version`.

---

## 6. Backend and Database Design

### 6.1 Database Isolation & Schema Naming
All synchronization tables reside within the `yakusoku_sync` PostgreSQL schema. Foreign keys reference `yakusoku_auth.users(id)` with `ON DELETE CASCADE`. Direct access from Supabase PostgREST roles (`anon`, `authenticated`) is revoked.

### 6.2 Proposed PostgreSQL Schema DDL

```sql
-- Create dedicated schema
CREATE SCHEMA IF NOT EXISTS yakusoku_sync;

-- Revoke permissions from Supabase PostgREST roles
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'anon') THEN
        REVOKE ALL ON SCHEMA yakusoku_sync FROM anon;
        ALTER DEFAULT PRIVILEGES IN SCHEMA yakusoku_sync REVOKE ALL ON TABLES FROM anon;
    END IF;
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'authenticated') THEN
        REVOKE ALL ON SCHEMA yakusoku_sync FROM authenticated;
        ALTER DEFAULT PRIVILEGES IN SCHEMA yakusoku_sync REVOKE ALL ON TABLES FROM authenticated;
    END IF;
END $$;

-- 1. Registered Devices
CREATE TABLE yakusoku_sync.sync_devices (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES yakusoku_auth.users(id) ON DELETE CASCADE,
    device_name VARCHAR(100) NOT NULL,
    device_type VARCHAR(30) NOT NULL DEFAULT 'phone',
    client_version VARCHAR(50) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_synced_at TIMESTAMPTZ,
    last_sync_ip VARCHAR(45),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    is_dormant BOOLEAN NOT NULL DEFAULT FALSE,
    revoked_at TIMESTAMPTZ,
    CONSTRAINT uq_user_device UNIQUE (user_id, id)
);
CREATE INDEX ix_sync_devices_user_active ON yakusoku_sync.sync_devices(user_id, is_active, is_dormant);

-- 2. Monotonic User Sequence Generator with Compaction Watermark
CREATE TABLE yakusoku_sync.user_sync_sequences (
    user_id UUID PRIMARY KEY REFERENCES yakusoku_auth.users(id) ON DELETE CASCADE,
    current_version BIGINT NOT NULL DEFAULT 0,
    min_retained_version BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 3. Device Cursors
CREATE TABLE yakusoku_sync.sync_cursors (
    device_id UUID PRIMARY KEY REFERENCES yakusoku_sync.sync_devices(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES yakusoku_auth.users(id) ON DELETE CASCADE,
    last_sync_server_version BIGINT NOT NULL DEFAULT 0,
    last_sync_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 4. Categories
CREATE TABLE yakusoku_sync.sync_categories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES yakusoku_auth.users(id) ON DELETE CASCADE,
    name VARCHAR(255) NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0,
    flags BIGINT NOT NULL DEFAULT 0,
    hidden BOOLEAN NOT NULL DEFAULT FALSE,
    server_version BIGINT NOT NULL,
    client_modified_at BIGINT NOT NULL,
    is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    deleted_at TIMESTAMPTZ,
    CONSTRAINT uq_sync_categories_user_name UNIQUE (user_id, name)
);
CREATE INDEX ix_sync_categories_version ON yakusoku_sync.sync_categories(user_id, server_version);

-- 5. Anime Entries
CREATE TABLE yakusoku_sync.sync_anime (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES yakusoku_auth.users(id) ON DELETE CASCADE,
    source_id BIGINT NOT NULL,
    url TEXT NOT NULL,
    title TEXT NOT NULL,
    artist TEXT,
    author TEXT,
    description TEXT,
    genre JSONB NOT NULL DEFAULT '[]'::jsonb,
    status INTEGER NOT NULL DEFAULT 0,
    thumbnail_url TEXT,
    background_url TEXT,
    favorite BOOLEAN NOT NULL DEFAULT TRUE,
    date_added BIGINT NOT NULL,
    viewer_flags BIGINT NOT NULL DEFAULT 0,
    episode_flags BIGINT NOT NULL DEFAULT 0,
    season_flags BIGINT NOT NULL DEFAULT 0,
    season_number DOUBLE PRECISION NOT NULL DEFAULT -1.0,
    update_strategy INTEGER NOT NULL DEFAULT 0,
    memo JSONB NOT NULL DEFAULT '{}'::jsonb,
    server_version BIGINT NOT NULL,
    client_modified_at BIGINT NOT NULL,
    is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    deleted_at TIMESTAMPTZ,
    CONSTRAINT uq_sync_anime_user_source_url UNIQUE (user_id, source_id, url)
);
CREATE INDEX ix_sync_anime_version ON yakusoku_sync.sync_anime(user_id, server_version);

-- 6. Anime-Category Links
CREATE TABLE yakusoku_sync.sync_anime_categories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES yakusoku_auth.users(id) ON DELETE CASCADE,
    anime_id UUID NOT NULL REFERENCES yakusoku_sync.sync_anime(id) ON DELETE CASCADE,
    category_id UUID NOT NULL REFERENCES yakusoku_sync.sync_categories(id) ON DELETE CASCADE,
    server_version BIGINT NOT NULL,
    is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    deleted_at TIMESTAMPTZ,
    CONSTRAINT uq_sync_anime_category UNIQUE (user_id, anime_id, category_id)
);
CREATE INDEX ix_sync_anime_categories_version ON yakusoku_sync.sync_anime_categories(user_id, server_version);

-- 7. Episodes and Watch Progress (Generation-Aware)
CREATE TABLE yakusoku_sync.sync_episodes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES yakusoku_auth.users(id) ON DELETE CASCADE,
    anime_id UUID NOT NULL REFERENCES yakusoku_sync.sync_anime(id) ON DELETE CASCADE,
    url TEXT NOT NULL,
    name TEXT NOT NULL,
    episode_number DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    progress_generation INTEGER NOT NULL DEFAULT 1,
    seen BOOLEAN NOT NULL DEFAULT FALSE,
    bookmark BOOLEAN NOT NULL DEFAULT FALSE,
    fillermark BOOLEAN NOT NULL DEFAULT FALSE,
    last_second_seen BIGINT NOT NULL DEFAULT 0,
    total_seconds BIGINT NOT NULL DEFAULT 0,
    last_seen_at BIGINT,
    memo JSONB NOT NULL DEFAULT '{}'::jsonb,
    server_version BIGINT NOT NULL,
    client_modified_at BIGINT NOT NULL,
    is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    deleted_at TIMESTAMPTZ,
    CONSTRAINT uq_sync_episodes_user_anime_url UNIQUE (user_id, anime_id, url)
);
CREATE INDEX ix_sync_episodes_version ON yakusoku_sync.sync_episodes(user_id, server_version);
CREATE INDEX ix_sync_episodes_anime_id ON yakusoku_sync.sync_episodes(anime_id);

-- 8. Anime Trackers
CREATE TABLE yakusoku_sync.sync_anime_trackers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES yakusoku_auth.users(id) ON DELETE CASCADE,
    anime_id UUID NOT NULL REFERENCES yakusoku_sync.sync_anime(id) ON DELETE CASCADE,
    tracker_id BIGINT NOT NULL,
    remote_id BIGINT NOT NULL,
    library_id BIGINT,
    title TEXT NOT NULL,
    last_episode_seen DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    total_episodes INTEGER NOT NULL DEFAULT 0,
    score DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    status INTEGER NOT NULL DEFAULT 0,
    started_watching_date BIGINT NOT NULL DEFAULT 0,
    finished_watching_date BIGINT NOT NULL DEFAULT 0,
    tracking_url TEXT NOT NULL DEFAULT '',
    private BOOLEAN NOT NULL DEFAULT FALSE,
    server_version BIGINT NOT NULL,
    client_modified_at BIGINT NOT NULL,
    is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    deleted_at TIMESTAMPTZ,
    CONSTRAINT uq_sync_trackers_user_anime_tracker UNIQUE (user_id, anime_id, tracker_id)
);
CREATE INDEX ix_sync_trackers_version ON yakusoku_sync.sync_anime_trackers(user_id, server_version);

-- 9. Custom Buttons
CREATE TABLE yakusoku_sync.sync_custom_buttons (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES yakusoku_auth.users(id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    is_favorite BOOLEAN NOT NULL DEFAULT TRUE,
    sort_index INTEGER NOT NULL DEFAULT 0,
    content TEXT NOT NULL,
    long_press_content TEXT NOT NULL,
    on_startup TEXT NOT NULL,
    server_version BIGINT NOT NULL,
    client_modified_at BIGINT NOT NULL,
    is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    deleted_at TIMESTAMPTZ,
    CONSTRAINT uq_sync_custom_buttons_user_name UNIQUE (user_id, name)
);

-- 10. User Preferences
CREATE TABLE yakusoku_sync.sync_preferences (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES yakusoku_auth.users(id) ON DELETE CASCADE,
    key VARCHAR(128) NOT NULL,
    type VARCHAR(16) NOT NULL,
    value JSONB NOT NULL,
    server_version BIGINT NOT NULL,
    client_modified_at BIGINT NOT NULL,
    is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    deleted_at TIMESTAMPTZ,
    CONSTRAINT uq_sync_preferences_user_key UNIQUE (user_id, key)
);

-- 11. Idempotency Records
CREATE TABLE yakusoku_sync.sync_idempotency_records (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES yakusoku_auth.users(id) ON DELETE CASCADE,
    device_id UUID NOT NULL REFERENCES yakusoku_sync.sync_devices(id) ON DELETE CASCADE,
    idempotency_key VARCHAR(64) NOT NULL,
    response_payload JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_sync_idempotency UNIQUE (user_id, idempotency_key)
);
CREATE INDEX ix_sync_idempotency_cleanup ON yakusoku_sync.sync_idempotency_records(created_at);
```

---

## 7. API Contract (`/api/v1/sync/*`)

All endpoints require HTTP Header `Authorization: Bearer <access_token>` and `X-Device-Id: <uuid>`.

### 7.1 Endpoints Overview

| Method | Endpoint | Description |
| :--- | :--- | :--- |
| `POST` | `/api/v1/sync/devices/register` | Register or update device metadata. |
| `GET` | `/api/v1/sync/devices` | List all registered devices for the authenticated user. |
| `DELETE` | `/api/v1/sync/devices/{device_id}` | Revoke a device registration. |
| `POST` | `/api/v1/sync/exchange` | Primary bidirectional delta exchange (Push + Pull). |
| `GET` | `/api/v1/sync/pull` | Read-only incremental pull for background checks. |
| `POST` | `/api/v1/sync/reset` | Complete baseline re-sync (full upload/download). |

---

### 7.2 Exchange Endpoint Specification

#### `POST /api/v1/sync/exchange`
- **Headers**:
  - `Authorization: Bearer <jwt>`
  - `X-Device-Id: 550e8400-e29b-41d4-a716-446655440000`
  - `Idempotency-Key: c9b22e11-37d4-4d29-a352-87ff819c9e88`

#### Request Payload:
```json
{
  "since_version": 42,
  "client_timestamp": 1793468400000,
  "mutations": {
    "categories": [
      {
        "name": "Action Favorites",
        "sort_order": 1,
        "flags": 0,
        "hidden": false,
        "client_modified_at": 1793468300000,
        "is_deleted": false
      }
    ],
    "anime": [
      {
        "source_id": 85739281,
        "url": "/anime/demon-slayer-s4",
        "title": "Demon Slayer: Kimetsu no Yaiba - Hashira Training Arc",
        "favorite": true,
        "date_added": 1793400000000,
        "viewer_flags": 0,
        "episode_flags": 0,
        "season_flags": 0,
        "season_number": 4.0,
        "update_strategy": 0,
        "categories": ["Action Favorites"],
        "memo": {
          "yakusoku.anilist_id": 166240,
          "user.notes": "Stunning animation in episode 1"
        },
        "deleted_memo_keys": ["user.temp_tag"],
        "client_modified_at": 1793468310000,
        "is_deleted": false
      }
    ],
    "episodes": [
      {
        "anime_source_id": 85739281,
        "anime_url": "/anime/demon-slayer-s4",
        "episode_url": "/anime/demon-slayer-s4/ep-1",
        "name": "Episode 1",
        "episode_number": 1.0,
        "progress_generation": 2,
        "seen": false,
        "bookmark": false,
        "fillermark": false,
        "last_second_seen": 120,
        "total_seconds": 1420,
        "last_seen_at": 1793468350000,
        "memo": {},
        "deleted_memo_keys": [],
        "client_modified_at": 1793468350000,
        "is_deleted": false
      }
    ],
    "preferences": [
      {
        "key": "pref_preserve_watching_position",
        "type": "boolean",
        "value": true,
        "client_modified_at": 1793468000000,
        "is_deleted": false
      }
    ]
  }
}
```

#### Response Payload (HTTP 200 OK):
```json
{
  "server_version": 45,
  "min_retained_version": 20,
  "has_more": false,
  "deltas": {
    "categories": [],
    "anime": [],
    "episodes": [
      {
        "id": "a1b2c3d4-e5f6-7a8b-9c0d-1e2f3a4b5c6d",
        "anime_source_id": 91823741,
        "anime_url": "/anime/jujutsu-kaisen-s2",
        "episode_url": "/anime/jujutsu-kaisen-s2/ep-12",
        "name": "Episode 12",
        "episode_number": 12.0,
        "progress_generation": 1,
        "seen": true,
        "bookmark": true,
        "fillermark": false,
        "last_second_seen": 1380,
        "total_seconds": 1400,
        "last_seen_at": 1793467000000,
        "memo": {},
        "server_version": 44,
        "is_deleted": false
      }
    ],
    "preferences": []
  }
}
```

#### Error Codes:
- `400 BAD_REQUEST`: Malformed JSON or validation failure.
- `401 UNAUTHORIZED`: Invalid or expired JWT token.
- `403 FORBIDDEN`: Device revoked (`DEVICE_REVOKED`).
- `409 CONFLICT`: Cursor is too old (`CURSOR_EXPIRED`). Response includes `min_retained_version` and requires client to execute `POST /api/v1/sync/reset`.
- `413 PAYLOAD_TOO_LARGE`: Batch exceeds 500 items or 5 MB.
- `429 TOO_MANY_REQUESTS`: Rate limit exceeded (10 exchanges / min).

---

## 8. Security and Privacy Model

1. **Per-User Isolation**: Every database query explicitly checks `WHERE user_id = current_user.id`. Foreign key constraints enforce tenant partitioning at the database engine level.
2. **Device Authentication**:
   - The `X-Device-Id` provided in the header must match an active record in `yakusoku_sync.sync_devices` owned by `current_user.id`.
   - Access attempts with another user's device ID are rejected with HTTP 403.
3. **Supabase Zero Trust Hardening**:
   - PostgREST roles `anon` and `authenticated` have all privileges revoked on the `yakusoku_sync` schema. Direct client connections cannot query synchronization tables.
4. **Idempotency & Replay Protection**:
   - Every exchange requires an `Idempotency-Key` header.
   - If network drops after the server commits the transaction, the client retries with the same key. The server returns the cached response payload from `sync_idempotency_records` without duplicate version increments.
5. **Payload Restrictions**:
   - Maximum batch payload size: 5 MB.
   - Maximum items per request: 500 records. Requests exceeding this receive HTTP 413.
6. **Data Privacy Exclusions**:
   - Keystore keys, tracker passwords/tokens, absolute file paths, and local storage URLs are strictly prohibited from synchronizing.
7. **GDPR / Account Deletion**:
   - When a user account is deleted from `yakusoku_auth.users`, all synchronization data in `yakusoku_sync` is deleted via cascading foreign keys (`ON DELETE CASCADE`).

---

## 9. Android Integration Design

### 9.1 Component Architecture

```mermaid
classDiagram
    class SyncCoordinator {
        +triggerSync(triggerType: SyncTrigger)
        +observeSyncStatus(): StateFlow~SyncStatus~
    }

    class SyncWorker {
        +doWork(): Result
    }

    class SyncRepository {
        +getPendingMutations(): PendingBatch
        +applyServerDeltas(deltas: SyncDeltas)
        +getLastSyncVersion(): Long
        +setLastSyncVersion(version: Long)
    }

    class LocalChangeTracker {
        +trackAnimeChange(animeId: Long)
        +trackEpisodeChange(episodeId: Long)
        +clearTrackedChanges(ids: List~Long~)
    }

    class SyncClient {
        +exchange(request: SyncExchangeRequest): SyncExchangeResponse
        +registerDevice(device: DeviceRegistration): DeviceInfo
    }

    SyncCoordinator --> SyncWorker : Enqueues WorkManager
    SyncWorker --> SyncRepository : Fetches & applies data
    SyncRepository --> LocalChangeTracker : Queries mutations
    SyncRepository --> SyncClient : Executes HTTP exchange
```

### 9.2 Layer Responsibilities
1. **`SyncCoordinator`**:
   - Central Kotlin singleton managing synchronization lifecycle and scheduling.
   - Listens to triggers:
     - On app launch / resume.
     - On player dismiss (after episode watched).
     - Manual swipe-to-refresh on Library screen.
     - WorkManager periodic background constraint (every 2 hours on unmetered network).
2. **`SyncRepository`**:
   - Encapsulates database transactions.
   - Sets `is_syncing = 1` in SQLite during server delta ingestion to suppress local triggers from generating false pending mutations.
   - Implements baseline reconciliation when server returns HTTP 409 `CURSOR_EXPIRED`.
3. **`LocalChangeTracker`**:
   - Manages a local queue table `sync_pending_mutations` in SQLite recording dirty entity IDs, mutation types (`UPSERT`, `DELETE`), and explicit `deleted_memo_keys`.
4. **`SyncClient`**:
   - Dedicated OkHttp networking client utilizing existing `AuthInterceptor`. Automatically handles JWT token injection and 401 token refresh.
5. **`SyncWorker` (`androidx.work.CoroutineWorker`)**:
   - Standard Android WorkManager worker.
   - Constraints: `NetworkType.CONNECTED`, exponential backoff retry.

---

## 10. Failure and Concurrency Test Specifications

This test-design matrix covers 13 core synchronization scenarios with explicit invariants to guide Milestone 11E and 11F test suites:

| Case | Initial State | Operation Sequence | Expected Server State | Expected Client State | Required Invariant |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **1. Stale Progress Updates** | Server has Ep 1 (Gen 1, seen=true, pos=1400s). | Device B (offline) submits Ep 1 (Gen 1, seen=false, pos=300s). | Ep 1 remains Gen 1, seen=true, pos=1400s. | Device B receives deltas and updates local Ep 1 to seen=true, pos=1400s. | `seen=true` is monotonic within the same generation. Stale offline progress never rolls back completion. |
| **2. Intentional Rewatches** | Server has Ep 1 (Gen 1, seen=true, pos=1400s). | Device A starts rewatch: increments to Gen 2, pos=60s, seen=false. Submits `/sync/exchange`. | Ep 1 updated to Gen 2, seen=false, pos=60s. Server version increments. | Device A confirmed at Gen 2. Device B on next sync adopts Gen 2. | Higher `progress_generation` strictly supersedes prior generation. Intentional rewatches succeed. |
| **3. Concurrent Rewatch Creation** | Server has Ep 1 (Gen 1, seen=true). Devices A & B both offline. | Device A starts rewatch (Gen 2, pos=120s). Device B starts rewatch (Gen 2, pos=300s). Both sync. | Ep 1 is Gen 2, seen=false, pos=300s (`MAX(120, 300)`). | Both devices converge on Gen 2, pos=300s. | Concurrent rewatches merge under within-generation rules without deadlock or corruption. |
| **4. Concurrent Metadata Updates** | Server Anime has memo `{ "anidb.id": 100 }`. | Device A sets `yakusoku.anilist_id = 269`. Device B sets `anidb.id = 200`. Both sync. | Anime memo has `{ "anidb.id": 200, "yakusoku.anilist_id": 269 }`. | Both devices converge with both namespaces intact. | Independent namespaces never overwrite one another. |
| **5. Metadata Deletion Conflicts** | Server Anime has `{ "user.notes.tag": "action" }`. | Device A modifies tag to `"thriller"` at $t_1$. Device B deletes tag at $t_2$ ($t_2 > t_1$). Both sync. | Key `"user.notes.tag"` is removed from memo. | Both devices converge with key removed. | Explicit key deletions obey timestamp ordering. Key is not resurrected. |
| **6. Unknown Namespace Preservation** | Server has memo with unknown `"future_ext.data": { "val": 42 }`. | Device A (older app) modifies `"user.notes"` and syncs. | `"future_ext.data"` remains completely untouched. | Device A receives `"future_ext.data"` preserved in payload. | Unrecognized namespaces are never stripped by older clients or backend. |
| **7. Duplicate Exchange Requests** | Server version is 50. | Client sends exchange with `Idempotency-Key: K1`. Network drops. Client retries with `Idempotency-Key: K1`. | Mutations applied exactly once. Server version remains 51. | Client receives identical cached HTTP 200 response. | Idempotent retry never increments server version twice or creates duplicate records. |
| **8. Device Cursor Advancement** | Device cursor is at 40. Current server version is 45. | Device performs exchange with 0 mutations (`since_version=40`). | Device cursor in `sync_cursors` updated to 45. | Device local cursor updated to 45. | Cursors advance monotonically to reflect acknowledged server state. |
| **9. Long-Offline Device Recovery** | Device C offline for 95 days (`since_version=10`). Server compacted tombstones up to version 30 (`min_retained=30`). | Device C attempts `/sync/exchange(since_version=10)`. | Server detects $10 < 30$, rejects with HTTP 409 `CURSOR_EXPIRED`. | Device C halts incremental sync; initiates `POST /sync/reset`. | No zombie resurrection: stale devices are never allowed to execute unsafe incremental sync. |
| **10. Tombstone Compaction Safety** | Active devices A & B have cursors 40 and 45. | Compaction job runs. | Only tombstones with $\text{version} < 40$ are purged. `min_retained_version` set to 40. | Devices A & B continue normal incremental sync without error. | Tombstones needed by active non-dormant devices are never compacted. |
| **11. Device Revocation** | User revokes Device B via `DELETE /api/v1/sync/devices/B`. | Device B attempts background sync. | Server checks `sync_devices.is_active` and returns HTTP 403 `DEVICE_REVOKED`. | Device B cancels WorkManager sync jobs and displays revocation alert. | Revoked devices are immediately barred from reading or writing sync data. |
| **12. Local Database Restoration** | Device restores `.tachibk` backup file. Local entities reset to backup state. | Device invalidates local cursor (`since_version=0`) and executes baseline sync. | Server merges backup entities with cloud catalog. | Device receives missing cloud records; local cursor updated to current version. | Backup restoration merges cleanly without wiping cloud state or creating duplicates. |
| **13. Interrupted Transactions** | Client submits exchange with 50 mutations. | Server encounters database disconnect or crash mid-transaction. | PostgreSQL transaction rolls back 100%. No partial mutations committed. | Client receives HTTP 500/503 or socket error; retains pending queue; retries. | Synchronization exchanges are strictly atomic ($ACID$). |

---

## 11. Test Strategy

### 11.1 Unit Tests
- **Domain Merging**:
  - `GenerationAwareEpisodeProgressTest`: Verify cross-generation dominance; verify within-generation monotonic OR and Max position; verify obsolete generation rejection.
  - `NamespaceAwareMemoMergeTest`: Verify independent namespace isolation, recursive dictionary merging, and explicit `deleted_memo_keys` handling.
- **Tombstone Expiration & Watermarks**: Verify dynamic calculation of `min_retained_version` based on active device cursors.

### 11.2 Integration Tests
- **FastAPI Sync Engine**:
  - `test_sync_exchange_monotonic_sequence`: Verify `current_version` increments by 1 per committed push.
  - `test_sync_idempotency_replay`: Verify duplicate requests with identical `Idempotency-Key` return identical response without incrementing version.
  - `test_stale_cursor_rejected`: Verify `since_version < min_retained_version` returns HTTP 409 `CURSOR_EXPIRED`.
  - `test_cross_user_isolation`: Verify User B cannot access User A's sync records or devices.

### 11.3 Concurrency & Simulated Multi-Device Tests
- Simulate two concurrent clients (Device 1 and Device 2) rapidly firing mutations to `/sync/exchange` targeting the same anime and episodes:
  - Assert zero deadlock errors in PostgreSQL.
  - Assert consistent final state on both devices after reconciliation.

### 11.4 Android Client Tests
- `LocalChangeTrackerTest`: Verify triggers write to `sync_pending_mutations` only when `is_syncing == 0`.
- `SyncWorkerTest`: Verify WorkManager properly retries with exponential backoff on network failure.

---

## 12. Risks, Assumptions, and Unresolved Decisions

### 12.1 Assumptions
1. **Source Extension Availability**: It is assumed that sources installed on Device A may or may not be installed on Device B. If an anime belongs to a source not installed on Device B, Yakusoku will display the entry with placeholder/cached metadata until the extension is installed.
2. **Payload Size**: The vast majority of anime libraries contain < 1,000 entries. A batch limit of 500 records per exchange request is sufficient for 98% of users, with pagination handling large libraries.

### 12.2 Trade-offs
- **Generation Counter vs Event Sourcing**:
  - *Trade-off*: A simple scalar integer `progress_generation` adds minimal database storage (4 bytes) while resolving intentional rewatches, avoiding the immense complexity of an append-only event-sourcing log.
- **Dynamic Compaction Watermark vs Static TTL**:
  - *Trade-off*: Dynamically tracking `min_retained_version` across active devices requires a watermark column, but completely guarantees safety against zombie record resurrections.

### 12.3 Decisions Requiring Product Input
1. **Explicit vs Implicit Rewatch UI**:
   - Should rewinding an episode to 0:00 automatically increment `progress_generation`, or should a new generation require an explicit "Restart Episode" / "Mark as Unwatched" action?
   - *Recommendation*: Explicit action or seek-to-beginning from finished state (> 95% complete) triggers Generation increment.
2. **Cellular Data Sync Policy**:
   - Should background synchronization run on metered cellular networks, or default to Wi-Fi only?
   - *Recommendation*: Default to unmetered (Wi-Fi), with a user toggle in *Settings > Account > Sync over cellular*.

---

## 13. Proposed Implementation Milestones (11E Onward)

- **Milestone 11E.1: Backend Schema & Alembic Migrations**
  - Create Alembic migration for `yakusoku_sync` schema and tables (including `progress_generation` and `min_retained_version`).
  - Implement SQLAlchemy models in `backend/app/models/sync.py`.
- **Milestone 11E.2: FastAPI Synchronization Services & Endpoints**
  - Implement Pydantic v2 schemas in `backend/app/schemas/sync.py`.
  - Implement `SyncService` with generation-aware progress, namespace-aware memo merging, and monotonic sequencing.
  - Implement `/api/v1/sync/*` router endpoints and unit/integration tests.
- **Milestone 11E.3: Android Local Change Tracking & SQLDelight Extensions**
  - Add `progress_generation` column to `episodes` table via SQLDelight migration (`137.sqm`).
  - Add `sync_pending_mutations` table in SQLDelight.
  - Implement `LocalChangeTracker` and suppress triggers during `is_syncing = 1`.
- **Milestone 11E.4: Android Sync Client, WorkManager & UI Settings**
  - Implement `SyncClient`, `SyncRepository`, and `SyncWorker`.
  - Add sync status indicators and device management screen in *Settings > Account*.
- **Milestone 11F: End-to-End Verification & Multi-Device Testing**
  - Deploy backend and execute multi-device synchronization test suite.
