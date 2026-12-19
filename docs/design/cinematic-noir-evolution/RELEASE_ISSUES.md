# Release issue register

These issues carry into Stage H release readiness. Passing a rerun does not close an intermittent failure.

| Issue | Evidence | Status and acceptance |
|---|---|---|
| Yakusoku startup ANR (#0052, #0056) | Stage E API 37 x86_64 emulator reported `Process ... failed to complete startup`; the device helper could not recover. Cause is unconfirmed. Earlier Phase 5.1 captures lacked a Yakusoku ANR trace. | Open. Capture an app-specific trace on a physical device or reliable emulator and establish cause before release acceptance. |
| #0027, two-device sync | Isolated PostgreSQL and local test coverage only. | Open. Require [device C](PHYSICAL_DEVICE_ACCEPTANCE.md#c-after-authorized-deployment) with actual replay. |
| #0032, feedback provenance | Merged library or legacy feedback can become explicit. | Deferred. No provenance rewrite authorized. |
| Native acceptance | Earlier captures predate H. The only AVD was powered off following previous ANRs. | Block release until current visuals, adaptive layouts, TalkBack, motion, real MPV and upgrades pass. |
| Production | No hosted inspection, migration or rollout. | Require authorized backup, role verification, feedback function update and [canary](PRODUCTION_DEPLOYMENT_RUNBOOK.md). |

## Stage H findings

- #0061 resolved for test ordering. Join the startup job on both engines. Five application and five playback recovery repeats passed. See [H1](STAGE_H_REPORT.md) for historical evidence and limits.
- #0074 resolved. Baseline observed 0 instead of 40,000 ms when flush skipped an in-flight write. Five repeated checkpoint tests passed.
- #0069 and #0070 resolved. The TasteFusion test omitted migrations required by the later index. SavedLibraryUiTest queried a content description on a text button. Both failed on 1c54b6ead and passed after repair.
- #0071 and #0072 resolved. Backend tests now share the correct SQLite session and use a fixed recency reference.
- #0073 resolved for composed offscreen cards. Check real transition visibility and refreshed recommendation lists on device.
- #0075–#0079 resolved locally. Profile insertion supports client-only defaults. Production signing, probe errors, cache logs and request validation were hardened. Existing deployments still require rollout.
- #0080 resolved. BehaviourSense replay now includes historical dependencies. Migration and integration tests passed.
- #0081 resolved. Logout clears local identity immediately, holds Loading until remote logout completes and rejects a late edit. Final Guest state and empty storage verified.
- #0082 resolved locally. Removed identity values and raw exception messages from Firebase authentication logs.
- #0083 open. The legacy catalog Gradle benchmark missed its warm latency budget twice. Preserve thresholds and repeat on a quiet reference host. See [timing evidence](REGRESSION_RESULTS.md).
- #0084 open. D8 Kotlin metadata rewrite warnings during fresh debug packaging. Review toolchain compatibility and exercise runtime reflection and serialization before distribution.

## Post-Release Candidate Patch 01 findings

- #0085 partial (repaired locally; device confirmation and production deploy open). Cold-start `LocalProfileStore` barrier reset (`AppModule.beforeStateChange`) killed Firebase sessions before `FirebaseAuth.currentUser` hydrated (`#0022` follow-on); `FirebaseAuthService.signInWithGoogle` lacked a `GetSignInWithGoogleOption` fallback on `NoCredentialException`; and `AccountEditor` exposed Supabase-only avatar/email actions to `FirebaseAuthenticated` users. Local unit and Compose UI tests pass after repair; physical-device sign-in/relaunch confirmation remains pending, and optional account sync against `https://api.yakusoku.app` remains blocked until authorized production deployment (`0003_account_sync_journal` migration + `FIREBASE_PROJECT_ID` + ADC).
- #0086 partial (repaired locally; device confirmation open). `YtieBehaviouralEngine.contentRefForEpisode` wrote `anime.source` (`LocalAnimeSource.ID = 0`) instead of the active playback `sourceId` for AniList entries, preventing Adaptive Source Selection from observing real playback usage. Fixed via `sourceIdOverride` and backed by `YtieEventRepository.getSuccessfulSourceUsageStats()` (`COUNT(DISTINCT playback_session_id)` on non-imported `MEDIA_LOADED` events); verified via SQLite and Anime Details tests, awaiting physical-device verification.

## Manga expansion M1

- M1-01 partial. M2 restores upstream-compatible manga package discovery and the Hub. See M2-01 and M2-02 for remaining acceptance.
- M1-02 open. Verify native reader rendering, gestures, page resume, chapter notifications, insets, TalkBack and adaptive navigation with disposable fixtures. Include profile switch, guest adoption, stale notification and revoked-storage tests. See [M1 acceptance](../../manga-expansion/MANGA_FUNCTIONAL_PRESERVATION.md).
- Stage H and Patch 01 remain in force. No change to #0027, #0052, #0056, #0083, #0084, #0085 or #0086. The project memory writer reused numeric ID 0085 for a separate M1 issue. Use the issue title and these M1 identifiers when cross-referencing.

## Manga expansion M2

- M2-01 open. Require a reliable Android device to verify system install, cancellation, trust, actual DEX loading, disable, update, revoke, removal, native reader rendering, profile isolation and Hub layouts. See [M2 handoff](../../manga-expansion/STAGE_M2_HANDOFF.md).
- M2-02 open. No live provider or repository is preapproved. Review origin, signer, content rights, age restrictions, account behavior and the provider's dependencies before authorized live acceptance. Controlled fixtures cannot establish third-party compatibility.
- M2-03 open. Validate D8 metadata warnings with device testing alongside #0084. Extension code runs in process. Verify restart after revocation and inspect provider-specific storage before release.
- M1-02, Stage H and Patch 01 remain open as recorded. Project memory reused number 0086 for a manga investigation. Keep the Patch 01 playback attribution issue separate.

## Manga expansion M3

- M3-01 open. Verify M3A Manga Home, Continue Reading routing/totals, Explore filters/pagination retry, Global Search scroll/query retention, and `MangaScreen` CTA transitions on a physical Android device with `LocalMangaSource` and controlled M2 fixture APK. See [M3 handoff](../../manga-expansion/STAGE_M3_HANDOFF.md).
- M3-02 open. Verify M3B native `ReaderActivity` overlay motion/reduced-motion toggle, 48 dp targets, hidden-overlay touch pass-through, `ReadingModePage` split/invert settings, rapid chapter switching, rotation/process-death restore, TalkBack focus order, and `reader_error` recovery on physical hardware.
- Upstream bug resolved locally in M3B (`2df9ec37e`): `ReadingModePage` bound `pref_dual_page_split` to `dualPageInvertPaged()` and `pref_dual_page_invert` to `dualPageRotateToFitInvert()`; verified fixed by `MangaReaderStageM3Test`. Hardware verification of split-page rendering remains open under `M3-02`.

## Manga expansion M4

- M4-01 open. Verify populated `MangaLibraryTab` display modes, custom categories, filter/sort chips, search, long-press selection without accidental reader launch, bulk read/unread/bookmark operations, Continue Reading consistency across Home/Details/Library/History, and absence of download actions on a physical Android device. See [M4 handoff](../../manga-expansion/STAGE_M4_HANDOFF.md).
- M4-02 open. Verify `MangaUpdatesTab` date headers (`Discovered` vs `Published`), filter chips, manual/scheduled `MangaLibraryUpdateJob` behavior, `MangaReadingHistoryScreen` identity/`Page N`/delete copy, `SettingsReaderScreen` global-vs-per-series preferences, media-aware `MoreScreen` (`You`) navigation, compact/expanded layouts, large fonts, and TalkBack focus order on physical hardware.
- Test-harness observation (resolved in M4 suite `278a0f6`): `MangaPersonalStageM4Test` isolated onto `@Config(sdk = [35])` with real `FeedbackRepository` after discovering `AnimeDetailsMetadataAndSourceTest` registers a relaxed `SourcePreferences` mock into the shared `@Config(sdk = [28])` `Injekt` registry. Production runtime is unaffected (`AppModule` binds `SourcePreferences` once at startup).

## Manga expansion M4.5

- M4.5-01 open. Verify on physical ARM64 hardware that reading consent (`ytie_reading`) stays off by default and independent of anime recording, that global and per-source incognito suppress `ytie_reading` rows, and that a disabled preference writes nothing after a reader session. See [M4.5 handoff](../../manga-expansion/STAGE_M4_5_HANDOFF.md).
- M4.5-02 open. Verify the 750 ms screen-centre sampling on real paged and webtoon readers: decoded-page requirement, recycled-holder clearing, failed-page clearing, chapter-generation fencing, post-input navigation producing no `VISIBLE` observation, and no sampling while the viewer is paused, backgrounded or unfocused. Automated coverage cannot establish real decode timing or hardware rendering.
- M4.5-03 open. Verify migration `147.sqm` on an upgraded install carrying real anime and manga data: schema `147` → `148`, no anime or manga table rewritten, integrity and foreign-key checks clean, and rollback by restoring the pre-upgrade backup. Emulator and JVM migration fixtures cover the SQL only.
- M4.5-04 open. Verify Home and Explore personalization on device against a populated M3 catalogue: ranked rails reuse the existing catalogue request (no extra source call), skip library and continue items, render nothing rather than a fabricated rail when evidence is absent, and refresh after the transfer toggle or a shared-choice change without a screen reload.
- M4.5-05 open. Verify the local evaluation and privacy controls in `PersonalizationSettingsScreen`: below-threshold sample warning instead of lift, separate manga and shared corrections, local JSON export contents, selective and full deletion, and that no reading or cross-media data appears in anime sync payloads. Hosted review of generated payloads is required before any transport change.
- Carried forward unchanged: #0052 and #0056 startup ANR investigation, #0083 catalogue benchmark variability, #0084 D8 metadata warnings, #0027 two-device account sync, #0085/#0086 Patch 01 device confirmation, M1-02, M2-01..M2-03, M3-01, M3-02, M4-01 and M4-02. No eager reading initialisation was added to anime startup.

## Manga expansion M5

- Carried open without hardware device verification (`adb devices -l` returned zero connected devices/emulators): `#0027` live two-device replay, `#0032` deferred feedback provenance, `#0052` & `#0056` physical-device startup ANR traces (lazy `MangaExtensionManager` and `ReadingStore` DI verified in `AppModule`), `Patch 01` `#0085/#0086` on-device verification, `M1-02`, `M2-01..M2-03`, `M3-01`, `M3-02`, `M4-01`, `M4-02`, and `M4.5-01..M4.5-05`. Consolidated into [PHYSICAL_DEVICE_ACCEPTANCE.md](PHYSICAL_DEVICE_ACCEPTANCE.md) Sections A–K.
- `#0083` retained open: in the full 147-class `-Xmx512m` Robolectric `:app:testDebugUnitTest --rerun` run on `54e47830e`, `RecommendationCatalogScaleTest` hit a cold `N=500` GC spike of `1186.542 ms` (`< 1000 ms` assertion), while warm median was `109.974 ms` and warm P95 was `166.072 ms`. Running `RecommendationCatalogScaleTest` in isolation passed 4/4 (`N=500` cold `43.412 ms`, warm median `55.883 ms`, warm P95 `72.894 ms`). Thresholds remain strict and unrelaxed.
- `#0084` retained open: `:app:assembleDebug` emitted 8,712 R8 `8.9.32` D8 frames for Kotlin `2.4.0` metadata on `:i18n` (`WARNING: D8: Unexpected error during rewriting of Kotlin metadata for class 'tachiyomi.i18n.MR$strings': com.android.tools.r8.internal.Yu0: Should never be called`); APK packages and passes `apksigner verify` cleanly.
- Resolved in Stage M5 host verification:
  - Schema `147 -> 148` migration parity in `YtieEngineAndStorageTest` and `check_upgrades.py` (`139 -> 148` anime/YTIE 126 objects; `24 -> 33` manga 26 objects with documented upstream `26.sqm` `mangas_categories.last_modified_at` & trigger drift).
  - Test-order `Injekt`, dispatcher, and relaxed-mock leakage across `MangaPersonalStageM4Test` (`UiPreferences`, `Dispatchers.Unconfined`), `AdaptiveSourceSelectionTest`, `YakusokuOnboardingGateTest` (`UiPreferences` real store), and `RecommendationQualityEvaluationTest SCENARIO 09` (JIT warmup, `0.04s` vs `< 50 ms`).
  - Orphan cohort guard in `RecommendationQualityEvaluator.readingQuality` (`UnifiedReadingTest` 8/8, `UnifiedReadingIntegrationTest` 2/2).
  - Stale cross-profile notification route isolation via `NotificationReceiver.EXTRA_PROFILE_SLOT` across `ReaderActivity`, `PlayerActivity`, and `MainActivity` (`MangaProfileAndSyncIsolationTest` 2/2).
  - `MangaSourcePicker` `.weight(1f, fill = false)` sheet layout fix and `MangaRestorationTest` word-bounded regex allowing M5A `MangaAdaptiveSourceSelector` while isolating anime YTIE/playback.
  - `LiveAccountPersistenceTest` remains skipped (2 live Firebase tests) in offline host runs.


## Manga Repair 01

The signed debug candidate and exact checks are in the [repair report](../../manga-expansion/MANGA_REPAIR_PATCH_01_REPORT.md). The original phone extension package and manifest remain unavailable. Require native third-party DEX, matching-source reader and visual acceptance on the user's phone. Device steps are in section L. Retain the D8 Kotlin metadata issue (#0084). No production release or Project Velocity work is authorized.

## Patch 02

- Manga Repair 01. The user confirmed the reported manga problems resolved on their phone. Other release gates remain independent.
- #0098 fixed locally in `d37dc00ec`. Both You actions reach the same account editor. A Firebase-authenticated state triggered an unregistered journal policy lookup during composition. Production registration and route tests reproduced it and passed after repair.
- #0097 closed for the reported account settings problem by user confirmation on 8419. No phone crash trace was available. Broader recovery checks remain under [section M](PHYSICAL_DEVICE_ACCEPTANCE.md#m-patch-02--phone-confirmation-required).
- Cinematic Duality requires native acceptance in both orientations, including interruption, accessibility and reduced motion. See [Patch 02](../../../PATCH_02_REPORT.md). The user confirmed media switching works on 8419 and authorized Project Velocity.
- #0101. M4 unread-filter fixture failed intermittently in two broad runs. Concurrent first reads of the in-memory store can diverge. The isolated Android preference fixture passed the final 179-test run. Monitor future runs. No library production changes.
- #0084 remains open. D8 Kotlin metadata warnings recurred when assembling 8419. ZIP, AArch64 ELF and signature checks passed.

## Project Velocity V1

[Audit and evidence](../../project-velocity/STAGE_V1_REPORT.md) supersede the earlier Velocity start hold only. Release remains gated.

- #0107 extended the historical checker through migration 33. #0108 closed in [Velocity V2A](../../project-velocity/STAGE_V2_REPORT.md). Schema 35 reconciles both memo storage classes and category timestamp layouts. Strict historical checks and 17 focused tests passed. Physical upgrades, large-library disk pressure and Requery remain release checks.
- #0102 player font streams and detached jobs, #0103 fusion input fingerprint and failed reads, and #0109 update cancellation require targeted fault tests. No resulting production crash or data loss established.
- #0104 source timeout, #0105 filtered pagination and #0106 stale page feedback are tracked in the [refinement backlog](../../project-velocity/UI_UX_REFINEMENT_BACKLOG.md).
- #0052/#0056, #0083, #0084, #0085 recovery, #0086 playback attribution, #0027 live replay and deferred #0032 provenance retain their prior gates. M1–M5 native extension, playback, reader, consent, upgrade, UX and quality checks remain independent. No hosted deployment, live cross-device sign-off or manga synchronization.

## Velocity V2

- #0111 fixed in c0bd7aabc. The first assembled archive omitted Rust. The final assembly checks AGP output and contains all four ABIs. See [verification](../../project-velocity/STAGE_V2_REPORT.md).
- #0112 open. Six unchanged ARM64 libraries have ELF LOAD alignment below 16 KiB. Verify on 16 KiB devices and assess upstream replacements before release. Rust and APK ZIP alignment pass. #0084 recurred during D8 including the kept JNI class. Existing release gates remain in force.

## Velocity V3

[Evidence and handoff](../../project-velocity/STAGE_V3_HANDOFF.md) retain startup ANRs #0052 and #0056, legacy latency variability #0083, D8 #0084 and ELF #0112. Strict schema 35 passed again (#0108 closed). #0114 added dispatch-time privacy checks after a failed storage test. Retest off/on, deletion and in-flight transactions on disposable devices. No physical JNI, upgrade, minified, native, quality, cross-device sync, feedback provenance or production acceptance follows from the host checks. All unrelated gates remain in force.

## Velocity V4

[Host verification](../../project-velocity/STAGE_V4_REPORT.md) leaves #0052/#0056, #0083, #0084, #0112, #0032, #0027, physical JNI/fallback, upgrades, minified execution, comprehensive native acceptance, genuine quality, recovery, synchronization and deployment open. Check the compact selector on real phone and rail layouts. Exercise delayed intelligence writes during consent revocation, profile activation and deletion. No physical or release acceptance from host tests.

## Velocity V5

[Integrity and limits](../../project-velocity/V5_DATA_INTEGRITY_REPORT.md). Strict schema parity keeps #0108 resolved. Retain #0052/#0056, #0083, #0084, #0112, #0032, #0027, device upgrade, physical JNI and fallback, minified runtime, selector screenshots, comprehensive native acceptance, recommendation quality, feedback provenance, deployment and cross-device sync. Bulk deletion can block a second SQLite reader under the host rollback journal. Measure actual device writer contention before drawing runtime conclusions.

## Velocity V6

#0027 stays open pending authorized deployment and real two-device sync.
[Local verification](../../project-velocity/V6_SECURITY_AND_SYNC_INTEGRITY_REPORT.md)
covers synthetic accounts only. #0032 remains deferred. Recheck same-owner
retry tails and small pushes before rollout. #0052, #0056, #0083, #0084
and #0112 remain open.

## Velocity V7

#0052 and #0056 remain untraced on hardware. #0084 reproduced in D8. #0112 affects six libraries in each 64-bit split. #0128 blocks minification pending a benchmark Firebase client. #0127 is a host C2 crash, separate from #0083 latency variation. See [V7 evidence](../../project-velocity/STAGE_V7_REPORT.md).

## Velocity V8

[Current dispositions](../../project-velocity/V8_ROOT_CAUSE_REGISTER.md) separate #0052 from #0056 and #0083 from #0127. Keep #0084, #0112, #0128 and all device gates open. Check stopped worker notifications, MPV teardown, cancelled chapter retry and interrupted metadata lookup against the candidate.
