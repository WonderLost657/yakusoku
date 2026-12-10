# Phase 4 handoff

## Baseline and status

Started on clean `main` at `2bf5b31a6`. Read Phase 3 report and handoff, Phase 2 and 1F reports, YTIE checklist, TasteRank architecture and decisions, backend documentation and the approved Account and Sync reference. See [architecture and data contract](PHASE_4_SYNC_ARCHITECTURE.md) and [checklist](PHASE_4_CHECKLIST.md).

Firebase sign-in currently skips the legacy library and feedback transports. Existing Supabase Auth and FastAPI identities are distinct. Existing databases and preferences have install-wide ownership. This is the first integration hazard. Keep new cloud writes gated until active local ownership, server authorization and consent agree.

## Checkpoint 1

- Backend owner-scoped journal, account isolation, and analytics boundary work are independent.
- Integrate Android projection and queue after settling identity and operation semantics.
- Validate with fixture-only tests. Docker has the local PostgreSQL 16 image. Backend has a virtual environment. Run a single Gradle process at a time.
- Use the existing native Account screen and `design/stitch-final/reference-code/21-account-sync.html`. Preserve normal guest playback.
- Production migrations and pushes require separate authorization.

## Checkpoint 2

- Architecture checkpoint `02f5374bd` records the old authorities and the new protocol. Existing Supabase sync and feedback paths stay separate during the Firebase rollout.
- Backend work added an additive Alembic journal, independent authentication verification, per-owner locking, typed basic payloads and generation fences. The initial fixture run passed four SQLite cases and one concurrent PostgreSQL case. Re-run after contract updates and review provider verification and migration boundaries.
- Android work in `data/accountsync` has an HTTPS transport, SQLite queue, cursors, library and category mapping, progress, legacy history, and portable settings adapters. Wiring, Android compilation, conflict replay tests, and safe erasure are in progress. Private record types remain gated pending typed validation.
- Account profile scoping and the date-boundary fix are separate work streams. A filename namespace alone does not close the profile-switch race. Require the actual persisted profile gate before enabling cloud operations.

## Checkpoint 3

- Committed backend foundation as `4bab52c6d`. Local tests passed 26 cases across the journal, auth and legacy regression slice. The optimized push prefetches existing rows and operation acknowledgements and commits once. PostgreSQL 16 concurrent writers and migration were separately exercised.
- Fixed SQLite interface generation by replacing arithmetic on EXISTS output with a typed mutation signal. Migration 146 was applied to an in-memory copy of the Phase 3 synthetic version-146 database. All 40 existing table counts and 15 playback sessions were preserved, with integrity `ok`.
- The Android Account screen now has the basic Firebase journal controls, explicit history confirmation, unmetered scheduling and cloud erasure queue. Existing Supabase sync stays on its previous path. User-triggered cloud-only erasure preserves the origin device's SQLite projection and pauses synchronization. Receiving devices fence old pending operations before resuming.
- Profile work uses frozen per-process SQLite and preference slots, commits auth and profile transitions before exit and gates network work by the verified principal. Player and reader guard their entrypoints. Shared storage, widgets and ongoing activity surfaces still need isolation verification. Keep the existing guest slot intact until the user chooses adoption or a separate account slot.
- Playback-session and timeline adapters have typed wire models and fixture tests. They remain disconnected until Android tests pass. Measured synced observations keep their original times and are distinguished by journal provenance. Legacy imported duration estimates remain excluded.
- Gradle lane is held by the root. First focused run log is `/tmp/yakusoku-phase4-android-tests.log`. Application Kotlin compiled. Check test results and rebuild after enabling accepted adapters. The previous APK on disk is Phase 3 until a new assemble and signature check succeed.
- Isolated ASGI benchmark is in `backend/tests/benchmark_account_sync.py`. It measures typed progress records in temporary SQLite files. Detailed behaviour, raw search, evaluation and derived payloads remain gated.

## Checkpoint 4

- Commits: `02f5374bd` (architecture audit), `4bab52c6d` (backend journal foundation), `da61f9580` (typed payloads, erasure cascade, batched push), `1915e2d4d` (Android journal, profile slots, YTIE restore). None were pushed.
- Verification this session. Backend: 13 tests across the journal, auth and YTIE schema slice, plus the PostgreSQL 16 concurrency case after `alembic upgrade head` applied `0001`→`0003`. The 100,000-record restore benchmark completed with duplicate uploads acked as `duplicate`. Android: focused suite of 64 tests passed (`AccountSyncStoreTest` 4, `YtieSessionSyncProjectionTest` 1, `LocalProfileStoreTest` 4, `ProfileImageCacheTest` 1, `AuthManagerTest` 20, `FeedbackTest` 21, `SyncManagerTest` 7, `ViewingContentWeightTest` 3, `ViewingIntelligenceExportTest` 2, `LocalPrincipalResolverTest` 1) and `:domain` `ViewingMetricsTest` passed 5 cases including the timezone-date bounds.
- Artifact: `:app:assembleDebug` succeeded and produced `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk` (99,605,707 bytes), signed `CN=Android Debug`, certificate SHA-256 `62037049…aab4ee`, APK SHA-256 `c87ca569f19e87d5fac94f83005dddca7cbc3c9df555357b91bc1c8c396b9295`.
- Still open. A real two-device restore and on-device YTIE replay were not run (no device/emulator here). Issue #0027 stays open for that. Issue #0032 is deferred until derived taste snapshots are enabled. Production backend migration/deploy and any push were not authorized and did not happen.
- Local PostgreSQL test container `p4-pg` may be removed with `docker rm -f p4-pg`.
