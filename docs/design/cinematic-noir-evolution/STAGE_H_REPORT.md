# Stage H engineering record

[Review index](STAGE_H_HANDOFF.md) · [Results and reproduction](REGRESSION_RESULTS.md) · [Open gates](RELEASE_CHECKLIST.md)

Started on clean main at 1c54b6ead. Prior G result 225/225 covers a focused subset and is excluded from new totals. Baseline sources include [G handoff](STAGE_G_HANDOFF.md), [Phase 5.1 closure](../../../PHASE_5_1_REPORT.md), [parity](../../../PHASE_5_1_PARITY.md) and [Phase 4 architecture](../../../PHASE_4_SYNC_ARCHITECTURE.md).

## H1. Reliability and data integrity

### Startup #0052 and #0056 remain open

Phase 5.1 recorded offline API 37 first displays of 17,068 and 22,411 ms plus a timeout after 25 s. Google Play Services and System UI stalls implicate the environment. Stage E also reported a Yakusoku process startup timeout. No retained app main-thread stack or Perfetto trace establishes cause. The earlier temporary host logs were unavailable in this session. Only a powered-off API 37 AVD was listed, without a connected phone. Repeating that failed recovery during a loaded Gradle run was ruled out. Host CPU is an i7-5600U, with 14 GiB available system RAM reported by Linux. No H startup benchmark was run. Cold and warm first frame, usable navigation and background completion are all unmeasured on this candidate.

Rechecked App registration, foreground callbacks and YTIE against the [earlier trace inventory](../../../PHASE_5_1_REPORT.md). Main-thread candidates are profile preferences, Injekt account and feedback resolution, keystore restore, theme and first-use EGL texture limit. The activity gates DB-dependent content on migration. Trace SQLDelight open and migration separately from app migration, network refresh and the splash. A foreground lock updates session state before asynchronous recovery. WorkManager schedules account, feedback, ContentSense, BehaviourSense and TasteFusion work. Their contention with Home queries is unmeasured. Viewing Intelligence is destination-driven. No evidence justified deferring essential initialization or changing splash timing. Use [A2](PHYSICAL_DEVICE_ACCEPTANCE.md) for the next trace.

### Database integrity

The old test created two partial tables and ran 143 through latest. Migration 139 creates ytie_playback_sessions, 140 adds incomplete flags, 141 adds ContentSense, 142 BehaviourSense, 143 TasteFusion, 144 performance indexes, 145 UTC windows and 146 account sync. The failure arose at the 144 index. The generated driver test now constructs the real subsystem migrations, checks 143 to 144 in isolation including both seeded values and eight TF tables, then continues through 147. No production DDL changed on Android.

Independently, [check_upgrades.py](check_upgrades.py) loads pre-YTIE SQLDelight schema declarations from 4f06acf3b, strips Kotlin adapters and named queries, runs every production SQL migration from 139 through 146 and backs up into fresh in-memory databases. The 143 and 146 object sets match historical trees 3c09905ac and da61f9580. SQLite 3.46.1 returned integrity ok and no FK violations at every step. Final 123 named objects, column specifications, index columns and FK definitions matched clean schema 147. Row comparisons preserve favorite, category membership, partial episode, history, tracking, events, sessions, timeline, profiles, evidence, correction and explicit preference fields. New sync records are seeded at 147 and checked in a backup, since no later migration exists. Synthetic rows demonstrate storage preservation. They do not validate every serialized payload. Legacy Supabase feedback is outside this DB. Device upgrades and keystore continuity still require B.

### Recovery and playback persistence

Stage E repeated run under variable load failed at YtieEngineAndStorageTest.kt:307 with `expected:<UNCLEAN_OR_PROCESS_DEATH> but was:<ACTIVE>`. The original test used real Dispatchers.IO and fake timestamps. Neither 50/150 ms delays nor event flushing waited for the foreground job, which reads the latest session, marks interruption, persists the new session and runs maintenance. A delayed initial write could also outlive the simulated process. The engine now returns the existing Job. Both simulated launches join it before proceeding. App lifecycle calls remain asynchronous. Five repeated app and five playback recovery runs passed, preserving null crash end times and event assertions. This resolves the test ordering defect. The historical failing schedule itself was not captured.

The H baseline also caught `expected:<40000> but was:<0>` at line 774. A writer removed a checkpoint before committing it under playbackPersistMutex. A concurrent flush could see an empty map and skip the lock. Removing the unlocked fast path makes flush wait for the transaction. Five repeated checks verified a single 40,000 ms timeline and selective deletion. No timeout or scoring changes.

SavedLibraryUiTest failed again on the original 360/1440 item. The card exposes visible button text, while the test requested an absent content description. The rail test now verifies body-to-Details without playback and separately invokes Resume episode. No eligibility, data or navigation change.

## H2. Regression and integration

- Source matching uses operation identity and returns successful episode loads to MatchingStatus.Idle. Cancellation and disposal must leave no stale success. Local fixture refresh, stream ordering and remembered choices remain subject to the [playback inventory](STAGE_E_CAPABILITY_INVENTORY.md). State tests cannot certify decoding or successful playback.
- Home and Explore previously invoked impression callbacks from composition, including entire offscreen groups. Card visibility now gates callbacks and the selected tab is checked. Explore also checks its selected category. The engine deduplicates per request. Confirm actual attribution during interrupted navigation on device.
- The event engine, edition timelines, ContentSense, BehaviourSense, TasteFusion, statistical TasteRank and evaluation remain distinct. Check the suite ledger for covered stages. Incremental/reopen, correction clearing, title feedback, deletion and invalidation tests exercise stored state. No learned model or synthetic recommendation quality was enabled.
- Viewing Intelligence now intersects timestamped active windows with half-open UTC ranges in overview and timed queries, including crossing sessions. Legacy rows without windows cannot supply exact partial duration. Starts remain starts. Pause, buffer, consumption, unique coverage, rewatch and completed episodes are separate measures. The seven detail groups cover habits, anime and episodes, content, recorded activity, playback experience, reliability and taste. Overlapping genre labels share the eligible annotated denominator for the selected weight. Verify actual buckets, calendar and drill-down in A7.
- Phase 4 keeps provider, issuer and subject separate. Durable operations, category generations, revision cursors and tombstones protect offline replay. Supported settings and playback projections do not imply sync of all inference corrections. Supabase feedback remains separate. No real accounts were accessed. #0027 and #0032 retain their prior boundaries.

## H3. Design

See [visual acceptance](VISUAL_ACCEPTANCE_REPORT.md). CinematicTabContent keys shared saveable state per tab. Inactive tabs clear semantics and consume initial pointer events. Stage G's reduced-motion handling, cache snap and stable-ID crossfade still need timing and assistive technology evidence.

## H4. Security and performance

- Removed connection strings, cache keys and exception text from Redis diagnostics and raw DB errors from public probes. Validation replies omit input and context. Production rejects the development JWT default and Settings suppresses input in diagnostics. A private secret is still mandatory. Check proxy and crash-report redaction on a controlled host.
- No tracked private key, keystore or .env file surfaced in the targeted filename check. Android BuildConfig reads public Supabase values. TokenStorage logs generic crypto failure messages. This is a scoped review, without a full secrets scan or runtime traffic capture. Manifest exports launcher, anime/manga deep links, tracking login and permission-protected Shizuku provider. Extension installation/deletion, foreground work, notification and network permissions require device policy review. Do not grant unrelated access during acceptance.
- Journal auth verifies Firebase with revocation checks or Supabase HTTPS identity, matching issuer and subject. Alembic 0003 revokes public journal access. Typed validation, ownership and feedback RLS were exercised locally. The RPC now supplies all required initial profile columns on ORM-created tables. Deployment must replace the installed function. Verify effective grants and erasure on the hosted schema separately.
- Recording, incognito, search opt-in, export, retention and deletion remain in scope for A7–A8. No new collection, uploads or model artifacts were added. Confirm cross-slot isolation and stale-cache removal after real restart.
- [Phase 3 host benchmark](../../../PHASE_3_REPORT.md) at 1M events and 100k sessions measured first/warm all-time overview 928.57/830.53 ms and all-time event reads 2,113.32/2,585.83 ms. The 30-day overview was 14.88/7.17 ms. [Phase 4](../../../PHASE_4_REPORT.md) restored 100k progress records in isolation. These are historical workloads. The H 200-anime TasteFusion benchmark is a regression check. No comparable native speedup is claimed. Profile first artwork decode, rapid tab switches, large library grids, paged history, report queries, ranking/rebuild and worker contention during playback with memory and frame traces. The catalog result and bounded parser change are detailed in the regression ledger.

## H5. Candidate

See [readiness](RELEASE_READINESS_REPORT.md), [physical acceptance](PHYSICAL_DEVICE_ACCEPTANCE.md) and [deployment procedure](PRODUCTION_DEPLOYMENT_RUNBOOK.md). No push, hosted change or distribution signing.

### Additional full-suite findings

[Regression evidence](REGRESSION_RESULTS.md) covers a second historical BehaviourSense fixture, logout ordering and a legacy catalog latency miss. Android authentication diagnostics now omit Firebase user IDs, web client ID and raw provider exceptions. The statistical engine retains artifact validation and cache invalidation. A targeted search for obvious token or password interpolation in Android and backend log calls found no additional direct matches. This search cannot rule out indirect disclosure.
