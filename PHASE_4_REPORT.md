# Phase 4 Account Synchronization 2.0

Status: implementation complete and verified in isolation. Production accounts, schemas and rules have not been changed or deployed.

## Architecture and deployment

The Android Firebase sign-in path and existing Supabase Auth accounts remain independent. Firebase supplies identity for the new Android journal. FastAPI verifies credentials and owns the journal in the existing managed PostgreSQL database. Supabase's legacy library/progress and feedback RPCs retain their existing authority. Matching email addresses do not link accounts.

The new journal uses additive Alembic revision `0003`. Its tables are in `yakusoku_auth`. The migration revokes access from `PUBLIC`, `anon` and `authenticated`. API ownership comes from a verified provider, issuer and subject. Firebase verification uses the official Admin SDK with revocation checking. The Supabase verification path checks the configured Auth endpoint. It inherits that service's token lifetime and revocation semantics.

The App uses HTTPS with logging, cookies, caching and redirects disabled for sync calls. Android stores local account credentials with the existing platform mechanisms. Supabase describes AES-256 encryption at rest and TLS in transit. Production settings and backups require separate verification. Detailed synchronization does not claim end-to-end encryption. [Supabase security](https://supabase.com/security), [Firebase session management](https://firebase.google.com/docs/auth/admin/manage-sessions).

### Local-first guarantees

- The local SQLDelight database and preferences work offline with no account. Playback is never blocked on sync.
- Cloud writes run only when signed in, sync enabled, consent granted for the category, and the active network is unmetered.
- Consent is per category. Library, settings and progress are always-on when sync is enabled. History needs its own confirmation. Playback timelines need history plus timeline. Behaviour, raw search, evaluation and derived payloads are always rejected.
- Each account gets a frozen per-process profile slot for its database and preferences; the guest slot is preserved until the user chooses adoption or a separate slot.
- Erasure is explicit. Cloud erase tombstones records and cascades to dependent timelines. The origin device keeps its local projection and pauses sync; receiving devices fence stale pending operations before resuming.

### Isolated deployment path

1. Provision or select a controlled PostgreSQL database with a valid `yakusoku_auth` migration chain. Use separate migration and application credentials where supported.
2. Install `backend/requirements.txt`. Set `DATABASE_URL` for the backend and `DATABASE_MIGRATION_URL` for the migration runner. Use TLS for hosted Postgres.
3. Set `FIREBASE_PROJECT_ID` to the Firebase project used by the test Android build. Provide official Application Default Credentials to the backend runtime. Keep service credentials outside Android and Git. [Firebase Admin setup](https://firebase.google.com/docs/admin/setup).
4. From `backend/`, check `python -m alembic current`, then apply `python -m alembic upgrade 0003` and verify the resulting revision. Check table privileges as the actual application, anonymous and authenticated database roles.
5. Serve FastAPI behind HTTPS. Android's default journal origin is `https://api.yakusoku.app`. Verify a controlled deployment with isolated account credentials before connecting a release build.
6. Validate initial restore on two devices and verify cursor replay, denied cross-account operations, expired and revoked authorization, and stale-device erasure. Test the current hosted quota and database role grants separately.

Production deployment requires explicit authorization and has not happened. The SQL downgrade drops the journal and is suitable for empty test databases. A populated production rollback must preserve the journal and follow the prior application's compatibility plan.

## What was built

- **Backend** (`backend/`, 13 source/test files). Owner-scoped journal API with per-owner locking, generation fences, revision cursors, idempotent operation IDs, tombstones and separate erase records. Strict typed payload schemas for library, category, membership, episode progress, history, settings, playback sessions and timelines. Independent Firebase/Supabase principal binding. Push bulk-prefetches acknowledgements and target rows and commits once.
- **Android**. `data/accountsync` transport, SQLite outbox and store, coordinator, runtime/module and library/settings/YTIE projections. `data/profile` frozen slot registry, activation barrier and principal resolver. Account screen journal controls with consent, unmetered scheduling and cloud-erase queue. Migration `146.sqm` adds the sync tables including `playback_id`.
- **Docs**. [Architecture and data contract](PHASE_4_SYNC_ARCHITECTURE.md), [checklist](PHASE_4_CHECKLIST.md), [handoff](PHASE_4_HANDOFF.md).

## Verification

| Check | Result |
| --- | --- |
| Backend SQLite/auth/YTIE slice | 13 passed |
| Backend PostgreSQL 16 concurrency | 1 passed after `alembic upgrade head` (`0001`→`0003`) |
| 100k-record restore benchmark | Completed; 100,000 progress records restored, duplicates acked `duplicate` |
| Android focused suite | 64 passed, exit 0 (`/tmp/p4-android-tests2.log`) |
| Domain `ViewingMetricsTest` | 5 passed, including half-open UTC bounds across a timezone date |
| Migration 146 on synthetic v146 DB | All 40 table counts and 15 playback sessions preserved, integrity `ok` |
| APK | `:app:assembleDebug` succeeded |

## Artifact

- Path: `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk` (99,605,707 bytes)
- Signature: `CN=Android Debug` (debug keystore); certificate SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`
- APK SHA-256: `c87ca569f19e87d5fac94f83005dddca7cbc3c9df555357b91bc1c8c396b9295`
- Not committed to Git (build output).

## Commits

- `02f5374bd` docs(sync): audit Phase 4 authority and define the journal contract
- `4bab52c6d` feat(sync): add verified account-owned PostgreSQL journal
- `da61f9580` feat(sync): type journal payloads, cascade erasure and batch push writes
- `1915e2d4d` feat(account): local-first account journal, profile slots and YTIE restore

None were pushed; the repository has no authorized remote action in this session.

## Deployment status

- Code implemented: yes.
- Verified in isolation (SQLite, PostgreSQL 16, Robolectric, benchmark): yes.
- Live production deployment: **no**. No production migration, backend deploy, push or two-device restore was performed. Issue #0027 (two-device / on-device YTIE verification) remains open. Issue #0032 (TasteFusion provenance) is deferred until derived snapshots are enabled.

## Remaining limits

- Two-device round trip and on-device YTIE replay require an Android device or emulator; none was available.
- Native screenshots were not captured for the same reason.
- Shared storage, widgets and ongoing-activity surfaces still need profile isolation verification; the player and reader entrypoints are guarded.
- Production hosted quota, database role grants and backup settings must be checked at deployment time.
