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
