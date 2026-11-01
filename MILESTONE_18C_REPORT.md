# Yakusoku Milestone 18C: Multi-Device Synchronization Engine Report

**Milestone**: 18C - Multi-Device Synchronization Engine  
**Status**: Completed & Verified  
**Date**: November 2, 2026  
**Target Services**: Android Client (Kotlin / WorkManager / SQLDelight), FastAPI Backend (Python / SQLAlchemy 2 async), Supabase PostgreSQL (`cppmzkvsnqziluiqaecg.supabase.co`)

---

## 1. Architecture Audit & System Inventory

### 1.1 Android Local Architecture
- **Local Persistence**: SQLDelight (`animes.sq`, `episodes.sq`, `history.sq`). Android SQLite tables already maintained `last_modified_at` and `version` columns with database triggers advancing versions upon local modifications.
- **Library Identification**: Animes are identified locally by unique IDs and URLs (e.g., `/watch/jujutsu-kaisen`). Episode progress is tracked via `last_second_seen`, `total_seconds`, and `seen` booleans.
- **Guest vs Authenticated Lifecycle**: Managed by [AuthManager.kt](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/domain/auth/service/AuthManager.kt). Guest mode operates entirely offline without calling backend APIs or attaching authentication headers. Upon logout, local tokens and sync cursors are wiped.

### 1.2 Canonical Backend Persistence & Cloud Schema
- **Database Backend**: Supabase PostgreSQL with schema isolation (`public` for shared app/sync tables, `yakusoku_auth` for auth session records).
- **Canonical Sync Tables**:
  - `public.anime_library(user_id, anime_key)`: Library entry status (`planned`, `watching`, `completed`, `paused`, `dropped`), favorites, user ratings, notes, version, and tombstone (`is_deleted`).
  - `public.watch_progress(user_id, anime_key, episode_key)`: Playback cursor (`progress_seconds`), duration, completion status, version, and tombstone (`is_deleted`).
  - `public.user_preferences(user_id)`: Cross-device user settings (`theme`, `preferred_audio`, `autoplay`, `preferred_language`), version.
  - `public.sync_state(user_id, device_id)`: Per-device tracking of cursor watermark (`sync_version`), device name, `last_sync_id` (for idempotency), and timestamps.

### 1.3 Recommendation Engine Coexistence
- The Python recommendation engine operates independently on `interaction_events`, `taste_profiles`, and `recommendation_history`.
- Watched episodes and library modifications synced to `public.anime_library` and `public.watch_progress` remain consistent with recommendation data sources without table overlap or duplicate schemas.

---

## 2. Sync Protocol & Incremental Cursors

### 2.1 Monotonic Versioning Model
- Each user maintains an incremental monotonic integer version sequence in the cloud.
- Any change committed to `anime_library`, `watch_progress`, or `user_preferences` receives `new_version = max(current_max, device_version) + 1`.
- Devices track their local high-water mark via `last_sync_version`.

### 2.2 Incremental Pull Workflow
- Clients call `GET /api/v1/sync/pull?device_id={uuid}&since_version={cursor}&limit=200`.
- The server queries records where `version > since_version` ordered by `version ASC`.
- Responses return `server_version`, `has_more`, and change lists (`library_changes`, `progress_changes`, `preference_changes`).
- If changes exceed `limit`, `has_more = true` signals the client to page immediately before advancing its committed cursor.

### 2.3 Push & Idempotency Workflow
- Clients generate a client UUID `sync_id` per push transaction.
- If network drops cause a retry with the identical `sync_id`, the backend detects `sync_state.last_sync_id == request.sync_id` and idempotently responds with the existing `server_version` without re-applying updates or duplicating increments.

---

## 3. Database Changes & Migrations

### 3.1 Migration File: `supabase/migrations/20261102_sync_engine.sql`
The migration applies safe, non-destructive `ADD COLUMN IF NOT EXISTS` statements and query indexes:

```sql
-- Migration: 20261102_sync_engine.sql
ALTER TABLE public.anime_library
    ADD COLUMN IF NOT EXISTS version bigint NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS is_deleted boolean NOT NULL DEFAULT false;

ALTER TABLE public.watch_progress
    ADD COLUMN IF NOT EXISTS version bigint NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS is_deleted boolean NOT NULL DEFAULT false;

ALTER TABLE public.user_preferences
    ADD COLUMN IF NOT EXISTS version bigint NOT NULL DEFAULT 1;

ALTER TABLE public.sync_state
    ADD COLUMN IF NOT EXISTS device_name text NULL,
    ADD COLUMN IF NOT EXISTS last_sync_id uuid NULL;

CREATE INDEX IF NOT EXISTS idx_anime_library_user_version ON public.anime_library(user_id, version);
CREATE INDEX IF NOT EXISTS idx_watch_progress_user_version ON public.watch_progress(user_id, version);
CREATE INDEX IF NOT EXISTS idx_sync_state_user ON public.sync_state(user_id);
```

### 3.2 Live Database Application
- Executed and verified directly against hosted Supabase instance (`db.cppmzkvsnqziluiqaecg.supabase.co:5432/postgres`).

---

## 4. Backend API Specification

Endpoints are implemented in [backend/app/api/v1/sync.py](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/app/api/v1/sync.py) under `/api/v1/sync` and protected by verified Supabase JWT bearer tokens:

### 4.1 `POST /api/v1/sync/push`
- **Authentication**: Bearer JWT (`sub` claim = `user_id`).
- **Body**: [SyncPushRequest](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/app/schemas/sync.py)
  - `device_id`: UUID
  - `sync_id`: UUID (idempotency key)
  - `device_name`: string (optional)
  - `library_updates`: List of `AnimeLibrarySyncItem`
  - `progress_updates`: List of `WatchProgressSyncItem`
  - `preference_updates`: `UserPreferencesSyncItem` (optional)
- **Response 200**: [SyncPushResponse](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/app/schemas/sync.py)
  - `sync_id`, `server_version`, `server_timestamp`, `accepted_library_count`, `accepted_progress_count`, `accepted_preferences`, `conflicts`

### 4.2 `GET /api/v1/sync/pull`
- **Parameters**: `device_id` (UUID), `since_version` (int, default 0), `limit` (int, 1..500, default 200).
- **Response 200**: [SyncPullResponse](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/app/schemas/sync.py)
  - `server_version`, `server_timestamp`, `has_more`, `library_changes`, `progress_changes`, `preference_changes`

### 4.3 `GET /api/v1/sync/state`
- **Parameters**: `device_id` (UUID).
- **Response 200**: [SyncStateResponse](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/app/schemas/sync.py)
  - `user_id`, `device_id`, `sync_version`, `last_synced_at`

---

## 5. Android Client Implementation

The Android synchronization engine is modularized across domain, data, and background workers:

1. **[SyncPreferences.kt](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/domain/sync/SyncPreferences.kt)**:
   - Manages persistent device UUID (`getOrCreateDeviceId()`), incremental version cursor (`lastSyncVersion()`), sync timestamp, enable/disable toggle, status (`IDLE`, `SYNCING`, `SUCCESS`, `ERROR`), and error message.
   - Cleared on user logout.
2. **[SyncModels.kt](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/data/sync/SyncModels.kt)**:
   - Kotlinx serialization DTOs reflecting the backend sync schemas with snake_case mapping.
3. **[SyncClient.kt](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/data/sync/SyncClient.kt)**:
   - OkHttp networking client communicating with `/api/v1/sync/push`, `/pull`, and `/state`.
4. **[SyncManager.kt](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/data/sync/SyncManager.kt)**:
   - Orchestrates bidirectional sync with concurrency protection via `Mutex`.
   - Bypasses execution when user is in Guest mode or sync is disabled.
   - Pushes dirty local library items and episode progress modified since last sync.
   - Pulls incremental remote changes from the server cursor and reconciles them into local SQLDelight repositories (`AnimeRepository`, `EpisodeRepository`, `UiPreferences`, `PlayerPreferences`).
5. **[SyncJob.kt](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/data/sync/SyncJob.kt)**:
   - Android WorkManager `CoroutineWorker` scheduled periodically (every 12 hours with connected network constraint) and runnable immediately on-demand (`SyncJob.syncImmediately(context)`).
6. **Dependency Injection & Lifecycle**:
   - `SyncPreferences`, `SyncClient`, and `SyncManager` registered in [PreferenceModule.kt](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/di/PreferenceModule.kt) and [AppModule.kt](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/di/AppModule.kt).
   - Injected into [AuthManager.kt](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/domain/auth/service/AuthManager.kt) to wipe cursors on logout.

---

## 6. Deterministic Conflict Resolution Rules

| Entity | Conflict Scenario | Resolution Rule |
| :--- | :--- | :--- |
| **Watch Progress** | Cloud record has `completed = true`, incoming push has `completed = false` | **Completion Protection**: The completed state is protected. The push is rejected unless the client possesses a strictly newer version *and* a newer watch timestamp. Returned in `conflicts` payload. |
| **Watch Progress** | Both incomplete, divergent playback seconds | **Progress Monotonicity & Intent**: Highest playback progress or latest watch timestamp wins. |
| **Library Status** | Concurrent updates from Device A and Device B | **Higher Version Wins**: If versions tie, the latest client update timestamp wins. |
| **User Preferences**| Concurrent changes to appearance/audio | **Field-level merge**: Non-null preference updates merge into user preferences with monotonic version bumping. |
| **Deletions** | Item removed on one device | **Tombstoning**: `is_deleted = true` is propagated incrementally so peer devices delete locally. |

---

## 7. Security Boundaries & Token Authorization

- **Identity Derivation**: User ID is extracted exclusively from the cryptographically verified Supabase JWT (`sub` claim). Requests cannot specify a foreign user ID.
- **Client Secrets**: Android client contains zero service-role keys or direct database credentials; it communicates strictly over authenticated REST endpoints via `SyncClient`.
- **Database Boundary**: Direct PostgreSQL access is restricted to the backend and migrations.

---

## 8. Verification Results

### 8.1 Backend Unit & Integration Tests (Pytest)
Command: `PYTHONPATH=backend backend/.venv/bin/pytest backend/tests`
- **Result**: **54 / 54 tests passed** in 10.93s.
- **Coverage**: Multi-device push & incremental pull, idempotency retry protection, completion protection conflict resolution, cross-user data isolation, unauthenticated & expired token rejection.

### 8.2 Android Unit Tests (JUnit 5 / MockK / Gradle)
Commands:
- `./gradlew :app:testDebugUnitTest --tests "eu.kanade.tachiyomi.data.sync.*"`
- `./gradlew :app:testDebugUnitTest --tests "eu.kanade.tachiyomi.data.auth.*"`
- **Result**: **All 6 sync tests passed** + **All 40 auth tests passed** (zero regression).
  - `SyncManagerTest > sync in Guest mode returns GuestSkipped without network calls`: PASSED
  - `SyncManagerTest > sync when disabled returns Disabled`: PASSED
  - `SyncManagerTest > sync pushes local library modifications and applies remote changes`: PASSED
  - `SyncManagerTest > sync sets status to ERROR and records message on network exception`: PASSED
  - `SyncManagerTest > SyncPreferences getOrCreateDeviceId generates stable UUID`: PASSED
  - `SyncManagerTest > SyncPreferences clear wipes cursors and errors`: PASSED

---

## 9. Simulated Two-Device Live Supabase Verification

Executed via [verify_live_sync.py](file:///home/bhaswat-pritam-kalita/.gemini/antigravity/brain/634bbf92-84c9-45f2-9d4e-4475fb962e88/scratch/verify_live_sync.py) against live Supabase PostgreSQL (`db.cppmzkvsnqziluiqaecg.supabase.co:5432/postgres`):

1. **Device A Push**:
   - Pushed library item `live-test-anime-1` (`watching`) and episode `ep-1` (300s, `completed=false`).
   - Server allocated `server_version = 1`. Accepted: 1 library, 1 progress, preferences accepted.
2. **Device B Incremental Pull (`since_version = 0`)**:
   - Pulled all changes. Received `server_version = 1`, 1 library item, 1 progress item (`ep-1` at 300s), audio pref `sub`.
3. **Device B Completion Push**:
   - Device B watched episode to end: pushed `ep-1` (1400s, `completed=true`).
   - Server allocated `server_version = 2`.
4. **Device A Stale Push & Completion Protection**:
   - Device A was offline with an old timestamp and pushed `ep-1` (450s, `completed=false`).
   - Server rejected stale update: returned 1 conflict with `reason: Episode completion preserved; stale incomplete position rejected`.
5. **Device A Incremental Pull (`since_version = 1`)**:
   - Device A pulled with cursor 1. Received 1 progress change (`ep-1` with `completed=true`, version 2). Device A caught up to completed state.
6. **Cleanup**:
   - Test user records were completely deleted from `public.watch_progress`, `public.anime_library`, `public.user_preferences`, and `public.sync_state`.

> [!NOTE]
> Testing Distinction: Automated test suite (54 backend tests, 46 Android unit tests) and simulated two-device verification against the live Supabase database have fully passed. Physical testing across two separate, active handheld Android devices connected to the same live user session was not executed in this headless CLI environment.

---

## 10. Deployment & Operational Runbook

### 10.1 Running Migrations
The sync engine migration is located at:
[supabase/migrations/20261102_sync_engine.sql](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/supabase/migrations/20261102_sync_engine.sql)

It is completely idempotent (`ADD COLUMN IF NOT EXISTS`, `CREATE INDEX IF NOT EXISTS`) and has already been verified on the hosted Supabase database. To apply to any new environment:
```bash
psql "$DATABASE_URL" -f supabase/migrations/20261102_sync_engine.sql
```

### 10.2 Starting the FastAPI Sync Backend
```bash
cd backend
source .venv/bin/activate
uvicorn app.main:app --host 0.0.0.0 --port 8000
```
Endpoints `/api/v1/sync/push`, `/api/v1/sync/pull`, and `/api/v1/sync/state` will immediately begin serving multi-device sync traffic.
