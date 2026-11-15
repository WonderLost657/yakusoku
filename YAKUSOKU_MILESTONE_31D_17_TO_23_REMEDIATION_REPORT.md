# Yakusoku Milestones 31D.17–31D.23 — Remediation Report

Date: 2026-11-15. One engineer/agent; no subagents, delegation, parallel AI sessions, commits, pushes or deployments.

## 1. Executive Summary

Implemented the independently safe fixes across the seven requested milestones. Notification transaction durability, scheduler model compatibility, synchronization clock normalization, PostgreSQL per-user stream serialization, version-group paging, download-worker completion, archive bounds/lifetime, season proof freshness, cour grouping, matching regexes, callback validation, username conflicts, bounded image streaming, startup gating and shared UI controls have source changes and focused regression coverage.

**This is not a claim that all seven milestones are fully verified or release-ready.** The focused backend run passed **25 tests**. Android tests were written but were not compiled or executed because Gradle is not authorized. Live providers, Android lifecycle/gesture behavior and JNI still need validation. Generation-aware rewatch fencing has no existing DTO/database contract and remains blocked. Full standalone feature-schema provisioning remains conditional/deferred rather than introducing conflicting ownership of hosted Supabase DDL.

No Android application identity, signing, launcher resources, dependency versions, native playback implementation or installed user data was changed. No APK was generated. No production database migration or credentialed external service request was performed. Only disposable PostgreSQL databases/container and in-memory/temporary SQLite fixtures were used for executed checks.

## 2. Repository Baseline

- Original branch: `main`.
- Original/current HEAD: `872d66d9d48e0053b6236d0ee0ea2c93433d0c2e`.
- Initial `git status --short`: empty; no pre-existing modifications or untracked files.
- The audit report was present and tracked. Its baseline `5a6f38ae8ade54b6f1ad170256e6a27db2b12611` was not assumed to be current; affected sources and tests were reopened.
- Dependency order followed: notifications → synchronization → worker/archive → schema contract → episode identity → callbacks/API → UI/resources → intersecting follow-up → combined review.
- Final tree deliberately contains unstaged source/test/report changes. Existing audit documentation is unchanged. No reset, reformatting pass, staging or commit was performed.

## 3. Milestone Completion Matrix

`COMPLETE` below means the scoped implementation and applicable isolated validation are complete. `PARTIAL` explicitly includes missing Android build/device evidence; it does not mean an unexecuted test passed.

| Milestone | Status | Addressed findings / implementation | Regression evidence | Limitation |
|---|---|---|---|---|
| 31D.17 | COMPLETE, scoped backend checks | F05-02 route-owned commits/rollback; atomic device-token upsert. F05-01 actual catalog/profile contracts and persisted provider targets. Failed deliveries remain pending. | Independent-session persistence, rollback, retries, real ORM scheduler fixture and delivery-failure tests pass. | Real FCM/provider delivery and concurrent scheduler deduplication are not end-to-end certified. Scheduler methods remain caller-transaction-owned. |
| 31D.18 | PARTIAL | F06-01 mixed-unit boundary adapter and conservative start-time cursor. F05-03 transaction-scoped PostgreSQL advisory lock; atomic version-group paging. Remote-origin updates suppress version echo, then reset flags atomically. | PostgreSQL concurrent devices/interleaved pull, same-record attempts, immediate retry, paging, existing reset rule and actual SQLite trigger tests pass. Kotlin timestamp fixtures written. | No generation-fencing contract; old request replay after an intervening sync is not durably receipted. Android/SQLDelight code generation and integration not run. |
| 31D.19 | PARTIAL | F08-02 reachable worker now owns/cancels network observation and suspends instead of spinning. F07-02 bounded slice reads and synchronized native handle/header/free operations; reader mapping leases defer unmap until streams close. | Coroutine worker, byte sentinel/EOF/close/concurrent-close and mapping-lease tests written. | Gradle/JNI/device tests not run; fake-source tests alone do not prove JNI position semantics or real archive decoding. |
| 31D.20 | PARTIAL / conditional deferral | F05-05 supported-mode ownership matrix and read-only missing-table/column checker. No duplicate public DDL introduced. | Fresh and repeated actual Alembic upgrade in a disposable PostgreSQL database confirms auth/catalog provisioning and missing public prerequisites. Checker detects missing fixture columns/tables. | Full standalone sync/notifications/recommendations cannot be declared provisioned. Hosted schema/RLS compatibility is not certified against a live project. |
| 31D.21 | PARTIAL | F02-03 checks full episode membership before proof acceptance. F02-01 pre-indexed part evidence, explicit part ordering and unverified missing-part offsets. F04-01 corrected raw regex escaping/bounds. | Added ongoing episode/proof, encounter-order/unknown count, isolated Part 2 and regex regressions; retained existing canonical rejection/recap/Bleach/stale-selection fixtures. | All Android/domain/source-api tests await authorized Gradle; ongoing provider behavior is not reproduced live. |
| 31D.22 | PARTIAL | F08-06 one-time pending browser session/state, exact scheme/host, no callback-triggered logout or replacement of an already logged-in account. F05-04 targeted uniqueness→409 with rollback. Invalid search enum now defaults safely. | SQLite and PostgreSQL username conflict/rollback checks pass. Callback state/replay tests written. | Browser/provider state echo, PKCE process recreation and Activity-level credential preservation need Android/live-provider validation. |
| 31D.23 | PARTIAL | F07-06 bounded streaming and atomic cache replacement; F07-04/F08-15 asynchronous migration gate; F01-02 state-owned nav visibility; F01-04 empty picker; F01-05 active thumb modifier retention; F08-03 independent backup source maps. PiP nullable aspect guard added. | Image-size/unknown-length/close, composition gate/waiter recreation, tablet state, wheel, thumb drag, backup-label and PiP fixtures written. | No Android compilation, Activity recreation, grid gesture, cache cancellation or physical-device verification. No measured memory/startup gains. |

The changed-file inventory at the end identifies files for each subsystem without regenerating the audit's repository-wide appendix.

## 4. Detailed Fixes

### 31D.17 — Durable notifications and scheduler contracts

Notification routes now commit before returning success, including the preferences GET that may create defaults. Commit errors roll back and return a sanitized 503; service/flush failures still pass through the existing rollback dependency. Global session semantics and other routes were not changed. Registration uses an atomic PostgreSQL/SQLite token upsert, so sequential/retried or competing token registrations do not depend on a select-then-insert race. Removal remains owner-filtered and repeatable.

Scheduler episode joins use `canonical_anime_id`. Targets use existing `ProviderAnimeMapping.provider_url`, matching the client's URL-keyed library contract, rather than nonexistent slugs or guessed canonical IDs. Unmapped catalogs are skipped. Recommendation features use keyword arguments and the existing `SqlAlchemyRecommendationRepository.get_profile` converter; no profile fields were invented. Library status selection uses the actual `paused` contract. Missing devices and failed pushes no longer mark a notification delivered. A successful delivery to one device still marks the record delivered; per-device delivery receipts remain outside scope.

Scheduler methods flush and retain caller-owned transaction semantics. They were not silently installed as a new automatic background service; callers must commit successful scheduler transactions. Production job enablement was not changed.

### 31D.18 — Clocks, stream ordering, paging and remote-origin writes

The defect was real, but changing every persisted timestamp would be less compatible than a boundary conversion. `SyncTimestamp` normalizes only modification timestamps and existing sync cursors. Library/progress payload dates use normalized UTC milliseconds. Selection includes the cursor's entire boundary second. The persisted cursor records the start of the sync, not its end, so edits arriving while the network operation is running remain eligible on the next pass. Small duplicates are preferable to silently skipped same-second edits.

PostgreSQL writers/readers acquire a transaction-scoped, namespace-prefixed, stable per-user advisory lock before reading/creating device state or allocating versions. This works across backend processes, unlike an in-memory mutex. Pulls share that boundary to avoid observing a later version head with an earlier entity snapshot. Distinct users normally use distinct keys; a theoretical 64-bit hash collision only causes extra serialization, not duplicate versions. READ COMMITTED/default engine behavior is the tested configuration.

Pagination now pages **whole committed version groups** across library, progress and preferences. A cursor cannot advance past rows omitted by an independent table limit or split one transaction's equal-version rows. `limit` bounds version groups, not individual entity rows; a single large push can therefore produce a large page. A future hard row bound needs a composite cursor or a change log, not unsafe truncation. Existing DTO shape remains intact. Android currently processes one returned page per synchronization invocation and preserves the returned cursor; additional pages continue on later invocations.

Follow-up confirmed that remote updates were passed as ordinary local mutations. `AnimeUpdate`/`EpisodeUpdate` now carry a default-false `fromSync` flag. Repositories set the existing `is_syncing` column for the remote update and reset it in the same transaction through new SQLDelight queries. This suppresses version amplification while ensuring the next genuine local edit is tracked normally. There is no new SQL column or migration. A real SQLite test executes the checked-in trigger definitions and verifies both suppression and subsequent local version changes.

Backend naive legacy timestamps are interpreted as UTC before comparisons. An accepted explicit reset is counted once, rather than twice. Existing completion/version/time protections remain; this is **not generation-aware rewatch protection**.

### 31D.19 — Worker and archive lifetime

`MangaDownloadManager` and `MangaDownloader` still invoke the legacy worker. Its infinite observation child is now scoped to an explicit worker wait. Queue/running/network state are checked with a suspending 250 ms interval, and observation is cancelled/joined when the worker finishes or is cancelled. Final cleanup stops a still-running downloader. No polling busy loop or backend dependency was added. Replacement-worker/download-start races still need WorkManager/device stress validation.

Archive reads validate `off`/`len`, support zero-length and EOF, preserve sentinel bytes using a capacity-limited `ByteBuffer.slice`, and reject reads/header access after close. Native read/header/free share a monitor and close is idempotent. A narrow `ArchiveSource` seam permits contract tests without loading JNI.

The owning `ArchiveReader` also maps memory used by returned streams. Its new mapping lease keeps mapped bytes alive until the owner and every open native stream release them; closing the reader rejects new streams while allowing existing ones to finish. This prevents a reader recycle from unmapping bytes underneath a live stream. Callers still must close every returned stream; leaking a stream can retain its mapping. No native MPV/Exo player was replaced.

### 31D.20 — Explicit schema prerequisite, not speculative duplicate DDL

The checked-in Docker Compose file deploys the backend only, and the README explicitly describes externally hosted Supabase PostgreSQL. Actual Alembic testing confirms the conditional audit finding: auth/catalog work, but public feature tables are not provided by that chain. Copying hosted SQL wholesale would also copy `auth.users`, RLS and RPC assumptions that do not match a plain backend-owned user database.

Added `missing_schema_objects(connection)` as a read-only compatibility check for required table/column names (including schema translation in disposable tests). It is not a type/index/constraint/RLS verifier, automatic migration, or automatic startup connectivity requirement. Full standalone provisioning is deferred pending one supported public-schema/identity ownership contract. This is an explicit incomplete deliverable, not a claim that a plain Alembic install now supports every feature.

### 31D.21 — Fresh episodes and trusted cour evidence

Stored projection validation reads all current local episode rows before accepting membership. Extra URLs/numbers invalidate the proof and re-enter the existing resolver rather than being filtered out and hidden. Existing source origin, row identity, franchise, canonical tag, target count and offset checks remain. Foreign-season rows are not admitted just because they are new. Existing synchronization remains responsible for preserving watched progress when refreshed episodes are reconciled; no episode URLs were replaced with temporary stream URLs.

Cour grouping pre-indexes explicit part seasons before processing unparted season titles. Explicit part numbering determines order; missing earlier parts, gaps or unknown counts remain unverified. A standalone later part no longer receives a verified zero preceding-cour offset. These changes do not infer shared provider catalogs from adjacency, and `CONTINUOUS_PART` foreign-ID guards remain unchanged.

Affected Kotlin raw strings now contain regex escapes once, with numeric/word boundaries. Positive multi-digit season numbers are parsed rather than misreading Season 20 as Season 2. Thresholds and ambiguous/foreign candidate rejection were not relaxed. Existing Solo Leveling/7.5 recap, Bleach 366, ongoing, persistence and stale-selection fixtures are retained for the authorized test run.

### 31D.22 — Safe callbacks and precise API conflicts

Browser launch stores a random state, expected callback host and a ten-minute start time. Callback consumption verifies the existing `aniyomi` scheme, matching host/state and expiry, then consumes pending state once. It accepts state from the query or fragment. A newer browser login replaces the older pending session. Malformed/cancelled callbacks finish without deleting credentials. An already logged-in tracker is not passed into a login method that could clear credentials on failure. Explicit settings logout is unchanged. Successful callback handling across all five providers still needs validation; providers that fail to echo OAuth state would be rejected rather than silently trusted.

Username updates translate only the known PostgreSQL username constraint (and its SQLite test equivalent) to 409 after rollback. Other integrity failures are re-raised through existing handling. A uniqueness precheck was not substituted for the database constraint. Invalid externally supplied search enum values select the default anime route instead of throwing during enum conversion.

### 31D.23 — Bounded work and stable interaction

Network image responses are capped at 20 MiB, including absent Content-Length/chunked reads. There is no `peekBody(Long.MAX_VALUE)` copy in the two fetchers. Cache writes consume the bounded source into a same-directory temporary file and rename only after successful completion. Failure removes the temporary file, preserves the previous complete file and propagates rather than decoding a consumed/truncated body. Disk-cache editors abort on failure; successful disk-cache paths close network responses. Local custom cover files are not newly size-limited. Very large legitimate remote covers can now fail with a bounded error; this tradeoff requires device testing.

MainActivity composes only a loading/error gate until the application-owned migration Deferred completes. Cancelling/recreating the waiter does not cancel or reinitialize migration. The completed result remains available in process; the old early release is not called. Cache cleanup and restored external-player results also wait for migration. Activity-result registration remains synchronous in `onCreate`, before the lifecycle registration deadline. The restored external result no longer uses main-thread `runBlocking`. Migration failure uses a safe resource-backed error message. The existing splash timeout may expose the loading/error screen, but never bypasses the database gate.

Bottom-navigation visibility is a StateFlow and no longer suspends a tablet sender waiting for a nonexistent receiver. WheelPicker observes layout inside the snapshot, emits no selection for empty/unmeasured content, and disallows manual input for an invalid item index. Both fast-scroller variants retain the draggable modifier while a thumb gesture is active. Anime and manga backup source names are stored independently. PiP sizing now tolerates null, nonfinite, zero or extreme MPV aspect values and leaves system sizing unchanged when unusable.

## 5. Database and Sync Compatibility

### Timestamp writer/reader contract

| Boundary | Existing representation / writer | Implemented compatibility |
|---|---|---|
| SQLDelight anime/episode modification fields | `strftime('%s','now')` triggers; migration 126 initializes seconds | Kept seconds; no destructive or mixed-unit table rewrite. |
| Legacy manga/chapter modification fields | Similar seconds-based schema/migration 26 | Unchanged; not incorrectly scaled along with anime sync fields. |
| Backup creation/restoration and legacy adapters | Pass through stored Long values; source dates/fetch dates are separate contracts | Backup serialization untouched; mixed modification values normalized only when synchronizing. |
| Android sync cursor | Milliseconds saved in SyncPreferences | Read compatibly; start-of-cycle marker and inclusive boundary second. |
| Outbound ISO dates | Previously `Instant.ofEpochMilli` on raw seconds | Normalize seconds/milliseconds first, then serialize UTC ISO timestamps. |
| Backend DateTime fields | Timezone-aware PostgreSQL; naive values possible in older clients/SQLite fixtures | UTC normalization for comparisons, no field-type/DDL change. |

The normalizer treats positive values below 100,000,000,000 as historical epoch seconds, otherwise milliseconds; zero/negative sentinel values normalize to zero. This targets contemporary library modification dates and is not a universal parser for arbitrary ancient/far-future timestamps. No persisted value is multiplied in place, and the conversion of a normalized modern value is idempotent. Previously missed historical edits are not automatically force-uploaded: doing so without generation-aware reconciliation could overwrite newer remote intent. A repair/rescan strategy remains part of the blocked sync rollout.

### Schema ownership matrix

| Mode / objects | Owner and supported prerequisite | Validation / status |
|---|---|---|
| `yakusoku_auth` users/sessions/rate limits/catalog/crawler tables | Alembic 0001/0002 | Fresh and repeated upgrades executed only in disposable PostgreSQL; mapped auth/catalog columns present. |
| `public.anime_library`, `watch_progress`, `user_preferences`, `sync_state` | Supabase SQL migration set | Required by backend sync; Alembic alone demonstrably lacks them. Live hosted constraints/RLS not tested. |
| Public recommendation and notification tables | Supabase recommendation/notification migrations | Checker reports absence or missing mapped columns; hosted RPC/identity reconciliation remains a deployment prerequisite. |
| Local Docker backend | Connects to separately provisioned database; no PostgreSQL service in checked-in Compose | Does not imply a complete fresh standalone schema. No production Compose deployment performed. |
| Full standalone PostgreSQL feature deployment | No unified versioned public-schema path currently established | Conditionally deferred/blocked. Requires explicit handling of hosted auth FKs, RLS, RPCs and backend users; no guessed duplicate ownership added. |

Advisory locking protects cooperating FastAPI sync processes. Uncoordinated direct SQL/PostgREST writers are not proven compatible. Immediate last-request retries keep their version; durable historical receipt replay after subsequent requests remains absent. No claim is made that the current version/time reset rule fences an obsolete completed state from a newer rewatch generation.

## 6. Anime Playback and Season Resolution

The canonical identity checks, current-request guards, existing resolver decisions, optional Kitsu fallback and on-demand stream loading were preserved. No production resolver or playback test was claimed to pass without Gradle. Existing regression suites retain Solo Leveling seasons/recap, Bleach, ongoing catalogs, foreign mappings, cached persistence and stale selection coverage. New tests focus on the proven missing rows, cour encounter order/unknown predecessors and corrected matching signals.

Native MPV/Exo playback and application IDs/signing were not replaced or reconfigured. The PiP change only validates dimensions before setting a system parameter. Stream URLs remain ephemeral; no code now persists resolved temporary URLs as canonical episode identity. Offline/local playback was not made dependent on successful backend access. Activity/player and archive stress validation remains outstanding.

## 7. Security Improvements

Implemented one-time expected callback state, non-destructive callback cancellation, preservation of existing logged-in trackers, sanitized commit failure, precise uniqueness handling and safe search-enum fallback. Session state contains a short-lived nonce/host/time, not OAuth credentials; existing login-service persistence was not replaced.

FileProvider roots/grant recipients and restored security preferences were not fully traced in this phase and are **NOT INVESTIGATED** for an additional change. No exploit conclusion is claimed. No global cleartext permission expansion was introduced. No credential values or live user data are included in this report.

## 8. Performance and Resource Changes

Source-level changes remove unbounded response peeking, cap network cover bytes, suspend the worker wait and move migration waiting off the main thread while gating consumers. Archive mappings now survive active streams and free once after the last lease. These are contract/ownership improvements, not measured speedups or proof of reduced heap on every image. No startup benchmark, frame tracing, allocation profiling, battery test or cache-hit measurement was run.

The default image limit, per-user push/pull serialization, whole-version pages and 250 ms worker observation interval are explicit tradeoffs. Large same-version pages and long-lived unclosed archive streams remain resource risks to monitor. No language/framework rewrite or dependency-version change was made.

## 9. Regression Test Matrix

Final executed command selected nine backend test files under pytest with temporary SQLite, local test secrets and an opt-in URL restricted to the disposable local `remediation` PostgreSQL database. Result: **25 passed in 5.71 seconds**. This was not the full repository suite. The final test log is retained at [final test log](/tmp/yakusoku-remediation-tests.txt). Intermediate fixture failures (quiet-hour defaults and an invalid test email domain) were corrected and rerun; no known failure remains in the final selected run.

| Test / suite | State | What it establishes |
|---|---|---|
| `test_notification_mutations_are_durable_and_retryable` | PASSED | Token, preferences, read states and removal survive new sessions; sequential retries safe. |
| `test_commit_failure_rolls_back_and_cannot_acknowledge_success` | PASSED | Commit failure produces sanitized 503 and rollback. |
| `test_route_commit_failure_rolls_back_database_write` | PASSED | Actual endpoint write is absent in a new session after injected failed commit. |
| `test_scheduler_uses_actual_catalog_and_profile_contracts` | PASSED | Actual ORM/profile converter and provider URL target, including fractional episode. |
| `test_failed_push_is_not_marked_delivered` | PASSED | Transient delivery failure remains pending. |
| Existing [test_notifications.py](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/tests/test_notifications.py) | PASSED in selected run | Service/API and no-credential push fixtures. |
| `test_pages_do_not_drop_rows_sharing_a_transaction_version` | PASSED | Whole-version pages, cursor continuation and immediate retry. |
| `test_existing_reset_rule_rejects_stale_reset_and_accepts_explicit_newer_intent` | PASSED | Existing version/time rule and zero reset/count, **not generation fencing**. |
| Existing [test_sync.py](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/tests/test_sync.py) | PASSED in selected run | Existing multi-device/conflict/idempotency contract on SQLite. |
| `test_postgres_serializes_devices_and_pull_between_commits` | PASSED on PostgreSQL 16 | Actual cross-session lock, simultaneous device attempts, same-record attempts and interleaved pull visibility. |
| `test_postgres_username_constraint_maps_to_conflict_and_rollback` | PASSED on PostgreSQL 16 | Actual asyncpg constraint mapping and usable rolled-back session. |
| `test_schema_checker_detects_missing_tables_and_columns_without_ddl` | PASSED | Checker behavior; test itself uses rollback-only fixture DDL. |
| `test_alembic_fresh_and_repeated_upgrade_documents_public_prerequisite` | PASSED on PostgreSQL 16 | Actual Alembic repeatability and public-schema provisioning limitation. Not a passing full-feature deployment test. |
| `test_username_conflict_rolls_back_and_preserves_session` | PASSED | HTTP 409 then authenticated reads/subsequent successful edit. |
| Existing [test_users_and_health.py](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/tests/test_users_and_health.py) | PASSED in selected run | Adjacent user/health route behavior with test DB. |
| `test_remote_apply_suppresses_version_echo_and_restores_local_tracking` | PASSED using in-memory SQLite | Executes checked-in triggers, verifies remote suppression, flag reset and next local version increment. Does not compile repository query bindings. |
| `SyncTimestampTest` | WRITTEN, NOT EXECUTED | Seconds/milliseconds/sentinel and same-second consecutive-cycle fixtures. |
| `DownloadWorkerLifetimeTest` | WRITTEN, NOT EXECUTED | Queue drain, disallowed network and cancellation release observer. |
| `ArchiveInputStreamTest`, `ArchiveMemoryTest` | WRITTEN, NOT EXECUTED | Slice sentinels/short reads/EOF/zero length/closed/repeated close, concurrent read/free and mapping owner/stream leases with fake native source. |
| Added `SeasonSwitchCoordinatorTest` case | WRITTEN, NOT EXECUTED | Appended ongoing episode rows invalidate stale proof and cause provider refresh. |
| Added `FranchiseOffsetCalculatorTest` cases | WRITTEN, NOT EXECUTED | Unparted first cour, reversed encounter order, unknown counts and isolated later part. |
| `MatchingRegexRegressionTest` | WRITTEN, NOT EXECUTED | Season/part/Roman/positive multi-digit/count/format boundaries and negative signals. |
| `TrackerLoginSessionTest` | WRITTEN, NOT EXECUTED | Wrong host/scheme/state, one-time consumption and replacement of older pending login. |
| `BoundedImageResponseTest` | WRITTEN, NOT EXECUTED | Known/unknown-length bounds, normal stream and close propagation (not full coroutine cancellation integration). |
| `StartupMigrationStateTest` | WRITTEN, NOT EXECUTED | Delayed migration and composition waiter recreation leave application Deferred alive. Not actual Activity recreation evidence. |
| `BottomNavVisibilityTest`, `WheelPickerEmptyTest`, `WheelPickerCompositionTest` | WRITTEN, NOT EXECUTED | No tablet receiver required; empty/unmeasured picker emits no fabricated selection. |
| `FastScrollerGestureTest` | WRITTEN, NOT EXECUTED | Staged list-thumb gesture across recomposition. Grid/fade/fling need device follow-up. |
| `BackupSourceMappingTest`, `PipAspectRegressionTest` | WRITTEN, NOT EXECUTED | Distinct labels for same source ID and nullable/invalid/valid PiP sizing. |
| Existing Android startup/recreation/native/provider suites | NOT EXECUTED | Require authorized Gradle and appropriate device/emulator setup. |

Changed Python files parsed with `ast.parse`; changed XML parsed successfully; `git diff --check` passed. These checks do not validate Kotlin types, generated SQLDelight APIs, Compose behavior, JNI or APK installability.

## 10. Deferred or Disproven Issues

| Issue | Classification / decision |
|---|---|
| Rewatch generation and old completed-state fencing | CONFIRMED missing contract; BLOCKED for full remediation. No `progress_generation`/equivalent exists across inspected DTOs/models/SQL. Requires explicit versioned Android/backend/hosted migration and upgrade policy. Existing completion protection remains. |
| Historical sync receipt replay | CONFIRMED limitation; deferred with sync protocol work. Only the latest per-device request is recognized; a durable replay ledger cannot be added invisibly to an unprovisioned hosted schema. |
| Remote-write trigger echo | CONFIRMED and fixed at repository transaction boundary; isolated actual-trigger regression passed. No infinite echo storm is claimed. |
| Periodic sync registration | HIGH CONFIDENCE missing setup call (targeted source search); deferred auth/enable/disable/guest lifecycle integration. Default-enabled preference alone is not authorization to enable new background requests. |
| Rapid season changes/stale responses | Existing current-selection/cancellation guards retained; no newly demonstrated race. New changes still need existing Android regression execution. |
| Player Activity retention/native ownership | POTENTIAL; constructor references and cleanup paths inspected only selectively, no retained-object/device evidence. No broad player rewrite. |
| PiP nullable aspect | HIGH CONFIDENCE defensive failure path; guarded with regression fixture. No claim that every PiP transition previously crashed. |
| Provider metadata cancellation | POTENTIAL; optional timeout path exists, blocking transport may outlive cancellation. Not changed without focused transport/cancellation tests. |
| Large candidate-cache retention | NOT INVESTIGATED further in this bounded follow-up; no measured memory claim. |
| Retired torrent service | POTENTIAL active-call reachability; startup stub retirement remains known. No loopback security-policy expansion or new torrent service. |
| Legacy manga downloader reachability | CONFIRMED through manager/downloader start calls; lifecycle fixed rather than deleting legacy functionality. |
| Alleged rate-limit zero/negative wait deadlock | DISPROVEN as previously reported; no change. |
| Blanket CONTINUOUS_PART foreign-ID exemption | Rejected; identity guard unchanged. |
| Main-thread AniSkip ANR claim | DISPROVEN execution context; IO-dispatched callback not relabeled main-thread blocking. |
| Full standalone public schema | CONDITIONAL / DEFERRED with tested evidence; no unsupported all-feature readiness claim. |

## 11. Remaining Work

1. Authorize focused Gradle compilation/tests, including SQLDelight code generation, app unit tests, domain/source-api tests, archive and presentation tests. **No Gradle command was executed.**
2. Run real JNI/archive decoding and close/recycle stress tests; fake-source lifetime checks do not replace native validation.
3. Validate actual Activity recreation during delayed migration, external result restoration, new intents during startup, tablet selection, empty/manual picker changes, list/grid drag/fling and native PiP.
4. Exercise valid/cancelled callbacks against all configured providers and process recreation, preserving existing credentials; verify OAuth state echo and existing MAL PKCE behavior.
5. Design a generation-aware reset and historical receipt contract, including obsolete completed-state rejection, mixed-client rollout and recovery for previously missed historical changes. Do not force-upload all old state as a shortcut.
6. Establish one supported public-schema/identity/RLS authority for standalone deployments and validate upgrades from real schema snapshots in disposable infrastructure. The current checker only covers names/columns.
7. Confirm endpoint configuration: SyncClient expects FastAPI `/api/v1/sync/*`; a bare Supabase project URL is not independently verified as serving those routes. No endpoint/identity migration was guessed here.
8. Measure startup/heap/gesture performance before quantifying improvements; stress large atomic sync batches and downloader replacement cancellation.

## 12. Final Code Review

The combined source review checked transaction ownership, driver constraint mapping, lock-before-version allocation, shared version-group cursors, timestamp/backup boundaries, remote-write flag reset, source/franchise guards, native/mapped-memory release ordering, callback ownership, image partial-file handling and migration-before-use consumers. Additional review corrected a missing StateFlow Compose import, retained Activity-result registration timing, guarded restored external results behind migration, covered empty picker manual input and preserved prior cache files until successful replacement.

No global database commit policy, application identity, signing configuration, dependency versions, launcher icons, production deployment or real data was changed. The only build-file edits add existing test dependencies to archive/presentation modules. SQL changes add named update queries against an existing flag, not schema migrations. Android source compilation remains unverified, so this report cannot certify no runtime regressions or complete application stability.

Final preservation checks and a compact changed-file inventory follow. The test container is stopped after validation; its disposable databases are not retained as deployment state.

### Final preservation checks

- HEAD still `872d66d9d48e0053b6236d0ee0ea2c93433d0c2e`; branch `main`. Initial working tree was clean.
- Existing audit report byte-for-byte matches HEAD: **True**.
- No changes to app build/signing/application ID, manifest or launcher resources. Core/archive and presentation-core build files only add existing test dependencies.
- Final inventory: 34 modified tracked files, 28 new files including this report. No tracked deletions or staged changes.
- `git diff --check`, changed Python AST parsing and changed XML parsing: passed. No Kotlin compilation implied.
- Disposable test container `yakusoku-remediation-31d-test` stopped successfully after validation (`--rm` removed the container). No production service was stopped.

### Changed implementation and regression files

- [YAKUSOKU_MILESTONE_31D_17_TO_23_REMEDIATION_REPORT.md](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/YAKUSOKU_MILESTONE_31D_17_TO_23_REMEDIATION_REPORT.md) — new.
- [app/src/main/java/eu/kanade/presentation/more/settings/screen/SettingsTrackingScreen.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/presentation/more/settings/screen/SettingsTrackingScreen.kt) — modified.
- [app/src/main/java/eu/kanade/presentation/startup/StartupMigrationState.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/presentation/startup/StartupMigrationState.kt) — new.
- [app/src/main/java/eu/kanade/tachiyomi/data/backup/restore/BackupRestorer.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/data/backup/restore/BackupRestorer.kt) — modified.
- [app/src/main/java/eu/kanade/tachiyomi/data/coil/AnimeImageFetcher.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/data/coil/AnimeImageFetcher.kt) — modified.
- [app/src/main/java/eu/kanade/tachiyomi/data/coil/BoundedImageResponse.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/data/coil/BoundedImageResponse.kt) — new.
- [app/src/main/java/eu/kanade/tachiyomi/data/coil/MangaCoverFetcher.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/data/coil/MangaCoverFetcher.kt) — modified.
- [app/src/main/java/eu/kanade/tachiyomi/data/download/manga/MangaDownloadJob.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/data/download/manga/MangaDownloadJob.kt) — modified.
- [app/src/main/java/eu/kanade/tachiyomi/data/sync/SyncManager.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/data/sync/SyncManager.kt) — modified.
- [app/src/main/java/eu/kanade/tachiyomi/data/sync/SyncTimestamp.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/data/sync/SyncTimestamp.kt) — new.
- [app/src/main/java/eu/kanade/tachiyomi/ui/entries/anime/SeasonSwitchCoordinator.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/ui/entries/anime/SeasonSwitchCoordinator.kt) — modified.
- [app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeScreen.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeScreen.kt) — modified.
- [app/src/main/java/eu/kanade/tachiyomi/ui/main/MainActivity.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/ui/main/MainActivity.kt) — modified.
- [app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerActivity.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerActivity.kt) — modified.
- [app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerUtils.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerUtils.kt) — modified.
- [app/src/main/java/eu/kanade/tachiyomi/ui/setting/track/TrackLoginActivity.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/ui/setting/track/TrackLoginActivity.kt) — modified.
- [app/src/main/java/eu/kanade/tachiyomi/ui/setting/track/TrackerLoginSession.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/ui/setting/track/TrackerLoginSession.kt) — new.
- [app/src/main/res/values/startup_strings.xml](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/res/values/startup_strings.xml) — new.
- [app/src/test/java/eu/kanade/presentation/startup/FastScrollerGestureTest.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/test/java/eu/kanade/presentation/startup/FastScrollerGestureTest.kt) — new.
- [app/src/test/java/eu/kanade/presentation/startup/StartupMigrationStateTest.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/test/java/eu/kanade/presentation/startup/StartupMigrationStateTest.kt) — new.
- [app/src/test/java/eu/kanade/presentation/startup/WheelPickerCompositionTest.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/test/java/eu/kanade/presentation/startup/WheelPickerCompositionTest.kt) — new.
- [app/src/test/java/eu/kanade/tachiyomi/data/backup/restore/BackupSourceMappingTest.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/test/java/eu/kanade/tachiyomi/data/backup/restore/BackupSourceMappingTest.kt) — new.
- [app/src/test/java/eu/kanade/tachiyomi/data/coil/BoundedImageResponseTest.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/test/java/eu/kanade/tachiyomi/data/coil/BoundedImageResponseTest.kt) — new.
- [app/src/test/java/eu/kanade/tachiyomi/data/download/manga/DownloadWorkerLifetimeTest.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/test/java/eu/kanade/tachiyomi/data/download/manga/DownloadWorkerLifetimeTest.kt) — new.
- [app/src/test/java/eu/kanade/tachiyomi/data/sync/SyncTimestampTest.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/test/java/eu/kanade/tachiyomi/data/sync/SyncTimestampTest.kt) — new.
- [app/src/test/java/eu/kanade/tachiyomi/ui/entries/anime/SeasonSwitchCoordinatorTest.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/test/java/eu/kanade/tachiyomi/ui/entries/anime/SeasonSwitchCoordinatorTest.kt) — modified.
- [app/src/test/java/eu/kanade/tachiyomi/ui/home/BottomNavVisibilityTest.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/test/java/eu/kanade/tachiyomi/ui/home/BottomNavVisibilityTest.kt) — new.
- [app/src/test/java/eu/kanade/tachiyomi/ui/player/PipAspectRegressionTest.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/test/java/eu/kanade/tachiyomi/ui/player/PipAspectRegressionTest.kt) — new.
- [app/src/test/java/eu/kanade/tachiyomi/ui/setting/track/TrackerLoginSessionTest.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/test/java/eu/kanade/tachiyomi/ui/setting/track/TrackerLoginSessionTest.kt) — new.
- [backend/app/api/v1/notifications.py](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/app/api/v1/notifications.py) — modified.
- [backend/app/api/v1/users.py](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/app/api/v1/users.py) — modified.
- [backend/app/db/schema_check.py](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/app/db/schema_check.py) — new.
- [backend/app/notifications/scheduler.py](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/app/notifications/scheduler.py) — modified.
- [backend/app/notifications/service.py](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/app/notifications/service.py) — modified.
- [backend/app/services/sync_service.py](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/app/services/sync_service.py) — modified.
- [backend/tests/conftest.py](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/tests/conftest.py) — modified.
- [backend/tests/test_android_sync_triggers.py](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/tests/test_android_sync_triggers.py) — new.
- [backend/tests/test_notification_durability.py](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/tests/test_notification_durability.py) — new.
- [backend/tests/test_schema_contract.py](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/tests/test_schema_contract.py) — new.
- [backend/tests/test_sync_postgres.py](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/tests/test_sync_postgres.py) — new.
- [backend/tests/test_sync_stream.py](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/tests/test_sync_stream.py) — new.
- [backend/tests/test_username_conflict.py](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/tests/test_username_conflict.py) — new.
- [core/archive/build.gradle.kts](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/core/archive/build.gradle.kts) — modified.
- [core/archive/src/main/kotlin/mihon/core/archive/ArchiveInputStream.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/core/archive/src/main/kotlin/mihon/core/archive/ArchiveInputStream.kt) — modified.
- [core/archive/src/main/kotlin/mihon/core/archive/ArchiveMemory.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/core/archive/src/main/kotlin/mihon/core/archive/ArchiveMemory.kt) — new.
- [core/archive/src/main/kotlin/mihon/core/archive/ArchiveReader.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/core/archive/src/main/kotlin/mihon/core/archive/ArchiveReader.kt) — modified.
- [core/archive/src/test/kotlin/mihon/core/archive/ArchiveInputStreamTest.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/core/archive/src/test/kotlin/mihon/core/archive/ArchiveInputStreamTest.kt) — new.
- [core/archive/src/test/kotlin/mihon/core/archive/ArchiveMemoryTest.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/core/archive/src/test/kotlin/mihon/core/archive/ArchiveMemoryTest.kt) — new.
- [data/src/main/java/tachiyomi/data/entries/anime/AnimeRepositoryImpl.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/data/src/main/java/tachiyomi/data/entries/anime/AnimeRepositoryImpl.kt) — modified.
- [data/src/main/java/tachiyomi/data/items/episode/EpisodeRepositoryImpl.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/data/src/main/java/tachiyomi/data/items/episode/EpisodeRepositoryImpl.kt) — modified.
- [data/src/main/sqldelightanime/dataanime/animes.sq](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/data/src/main/sqldelightanime/dataanime/animes.sq) — modified.
- [data/src/main/sqldelightanime/dataanime/episodes.sq](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/data/src/main/sqldelightanime/dataanime/episodes.sq) — modified.
- [domain/src/main/java/tachiyomi/domain/entries/anime/model/AnimeUpdate.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/domain/src/main/java/tachiyomi/domain/entries/anime/model/AnimeUpdate.kt) — modified.
- [domain/src/main/java/tachiyomi/domain/entries/anime/model/franchise/FranchiseOffsetCalculator.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/domain/src/main/java/tachiyomi/domain/entries/anime/model/franchise/FranchiseOffsetCalculator.kt) — modified.
- [domain/src/main/java/tachiyomi/domain/items/episode/model/EpisodeUpdate.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/domain/src/main/java/tachiyomi/domain/items/episode/model/EpisodeUpdate.kt) — modified.
- [domain/src/test/java/tachiyomi/domain/entries/anime/model/franchise/FranchiseOffsetCalculatorTest.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/domain/src/test/java/tachiyomi/domain/entries/anime/model/franchise/FranchiseOffsetCalculatorTest.kt) — modified.
- [presentation-core/build.gradle.kts](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/presentation-core/build.gradle.kts) — modified.
- [presentation-core/src/main/java/tachiyomi/presentation/core/components/VerticalFastScroller.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/presentation-core/src/main/java/tachiyomi/presentation/core/components/VerticalFastScroller.kt) — modified.
- [presentation-core/src/main/java/tachiyomi/presentation/core/components/WheelPicker.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/presentation-core/src/main/java/tachiyomi/presentation/core/components/WheelPicker.kt) — modified.
- [presentation-core/src/test/java/tachiyomi/presentation/core/components/WheelPickerEmptyTest.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/presentation-core/src/test/java/tachiyomi/presentation/core/components/WheelPickerEmptyTest.kt) — new.
- [source-api/src/androidUnitTest/kotlin/eu/kanade/tachiyomi/metadata/anilist/MatchingRegexRegressionTest.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/source-api/src/androidUnitTest/kotlin/eu/kanade/tachiyomi/metadata/anilist/MatchingRegexRegressionTest.kt) — new.
- [source-api/src/commonMain/kotlin/eu/kanade/tachiyomi/metadata/anilist/AnilistMatchingHelper.kt](/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/source-api/src/commonMain/kotlin/eu/kanade/tachiyomi/metadata/anilist/AnilistMatchingHelper.kt) — modified.
