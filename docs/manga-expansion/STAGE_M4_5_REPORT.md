# Stage M4.5 report — Unified Taste Intelligence

## Scope delivered

Stage M4.5 extends the existing YTIE engine to anime **and** manga (manhwa/manhua) instead of building a second engine. The Behavioural Event Engine, ContentSense, BehaviourSense, TasteFusion, TasteRank and Continuous Evaluation are reused unchanged in structure; a reading adapter feeds the same pipeline and one statistical engine scores both media.

- **Baseline commit:** `bd6f8a5e7` (Stage M4 HEAD)
- **Checkpoint commits (local only, not pushed):**
  - **M4.5A** `0dc9101de` — `feat(ytie): scope reading observations to consented visible reader sessions`
  - **M4.5B** `34e3c0658` — `feat(contentsense): map source manga metadata to work-level taxonomy`
  - **M4.5C** `c072ec053` — `feat(behavioursense): interpret repeated voluntary reading conservatively`
  - **M4.5D** `49d4a488b` — `feat(tastefusion): project reversible local cross-media priors and shared choices`
  - **M4.5E** `b8ef64a00` — `feat(tasterank): rank M3 catalogues on Home and Explore`
  - **M4.5F** `e6fc08a45` — `feat(ytie): expose manga evidence, controls, privacy and evaluation`
  - **M4.5G** — verification commit directly on `e6fc08a45`: verification, follow-up attribution, transfer-change invalidation, `ReadingStore` package move, docs and memory

### Design documents

| Document | Purpose |
| --- | --- |
| [UNIFIED_TASTE_INTELLIGENCE_ARCHITECTURE.md](UNIFIED_TASTE_INTELLIGENCE_ARCHITECTURE.md) | Shared engine, schema 148, reading adapter and isolation rules |
| [READING_BEHAVIOURAL_CONTRACT.md](READING_BEHAVIOURAL_CONTRACT.md) | Consent, sampling, session semantics and BehaviourSense cutoffs |
| [CROSS_MEDIA_PREFERENCE_MODEL.md](CROSS_MEDIA_PREFERENCE_MODEL.md) | Reversible, local-only projection and precedence rules |
| [MANGA_RANKING_INTEGRATION.md](MANGA_RANKING_INTEGRATION.md) | Home/Explore ranking, attribution and local evaluation |

## Checkpoints

### M4.5A — Reading observations

- `ytie_reading` and `ytie_local_choice` tables added to the frozen profile intelligence database by migration `147.sqm` (schema `147` → `148`). No manga-progress table changed and no anime table was converted.
- `ReadingObservation` carries a namespaced work key derived from source, local manga ID and a SHA-256 of the source locator. No raw locator, image, chapter text or query text is stored.
- `ReaderActivity` samples only the focused, resumed viewer at the screen centre every 750 ms, after successful image readiness, and requires the exact page instance in the current chapter generation. Recycled webtoon holders and failed pages clear bindings. Post-input navigation alone never counts.
- Reading consent (`ytie_reading`) is a **separate** control, default **off**. Enabling anime recording does not enable reading. Global incognito and per-source incognito both suppress recording.

### M4.5B — ContentSense reading adapter

- Source-provided genres and tags pass through the existing `SemanticFeatureExtractor` and taxonomy deduplicator; provenance keeps work, source, structured extraction, relevance and confidence.
- Classification requires an unambiguous explicit metadata label. Spoiler features are omitted. Unknown tags and missing annotations contribute nothing rather than a guessed value.
- Identity is source-local. AniList tracker results are never treated as catalogue availability, and no title join is used.

### M4.5C — BehaviourSense interpretation

- Requires navigation in two distinct sessions for the same work feature; at most one positive unit per work and feature, with up to four recent supporting observations.
- Conservative defaults: confidence `0.4`, magnitude `0.55`. No reading-speed baseline is fabricated; absence, failures and interruptions carry no polarity.
- The ledger uses an empty playback baseline so anime timing metrics are never implied for reading.

### M4.5D — TasteFusion projection

- Direct manga profile, explicit manga choices and timestamped inference rejections use separate keys. Shared choices stay local.
- Projection is opt-in (`ytie_transfer`, default **off**) and reversible: turning it off returns both media to direct evidence.
- Precedence: target explicit polarity → explicit shared choices → direct evidence → prior for absent features. A target rejection blocks transfer; features with direct target-medium evidence are skipped.
- Eligible: genres, narrative themes, setting, mood. Ignored: spoilers, exclusions, conflicted or unknown source preferences, inferred confidence below `0.2`. Prior confidence is scaled to 25% and no hard constraint is projected across media.
- Nothing is serialized into anime sync payloads. The cross-media profile is derived on demand and never uploaded.

### M4.5E — TasteRank on real catalogues

- Home and Explore rank the **existing M3 catalogue results**; no additional source request is issued for personalization.
- The statistical engine stays active. Learned ranking is not activated: there are no genuine labels yet.
- Skip library/continue items and the Home spotlight. Only positive-contribution or explicitly liked matches are shown; an empty rail is preferred to a fabricated one.
- Ranking cache invalidation covers candidate changes, consent, retention, choices, deletion, engagement and anime profile updates. Raw impressions and page changes do not trigger ranking.

### M4.5F — Local evaluation and controls

- `RecommendationQualityEvaluator` groups manga exposures and selections by surface and transfer mode, requiring a matching work and request inside 24 hours. Below 30 exposures the UI warns about sample size instead of reporting lift.
- Personalization exposes manga and shared scope, separate corrections, local JSON export and confirmed deletion (selective by work, or full reset).
- Reading Overview counts distinct engaged sessions, source-local titles and chapters within the latest 2,048 observations.

### M4.5G — Verification and follow-up attribution

- `ReadingStore` moved from `data.ytie` to `data.reading` so reader and manga UI paths contain no YTIE import, keeping the M4 isolation assertion (`MangaRestorationTest.mangaRoutesStayOutsidePlaybackAndYtie`) meaningful.
- New `readingFollowUps` attributes details visits, library adds and reading starts within 24 hours of the last qualifying selection per surface, so post-selection behaviour is measured without inventing session analytics.
- A `transferChanges` signal now invalidates already-displayed Home and Explore recommendations when the transfer toggle or shared choices change, closing the stale-recommendation gap (#0093).

## Verification

All checks ran against the final M4.5G code. Two import-order-only cleanups (`ReadingStore`, `StatsTab`) landed at the very end; `:app` was recompiled and `TasteRankIntegrationAndBenchmarkTest` plus `HomeScreenModelTest` reran green (30 passed, `BUILD SUCCESSFUL`). The APK below was rebuilt from the committed tree.

- **`:domain:testDebugUnitTest` (27 suites, 280 passed, 0 failed, 0 skipped):** includes the new `UnifiedReadingTest` (8): `visibilityAndDuplicatesDoNotEstablishPreference`, `rotationNavigationAndIdle`, `sourceEditionAndWorkLevel`, `sharedAndDirectPrecedence`, `correctionsStaySeparate`, `evaluationRequiresSameRequestAndSurface`, `actualRankingAndFallback`, `followUpsRequireSelectionAndWindow`. Existing `YtieTimelineAndFeatureTest`, `ReadingEvidence` and TasteFusion suites are unchanged and still pass.
- **`:source-api:testDebugUnitTest` (4 suites, 57 passed, 0 failed, 0 skipped):** `AnilistMetadataTest`, `MatchingRegexRegressionTest`, `AniZipEpisodeServiceTest`, `KitsuEpisodeServiceTest`.
- **`:app:testDebugUnitTest` combined run (12 suites, 101 passed, 0 failed, 0 skipped):** `HomeScreenModelTest` (25), `DiscoveryScreenModelTest` (14), `HomeScreenModelRuntimeIntegrationTest` (7), `TasteFusionIntegrationAndBenchmarkTest` (7, including the new `readingConsentIsolationAndReopen` consent/incognito/transfer/export/delete/reopen fixture), `MangaPersonalStageM4Test` (10), `AnimeDetailsMetadataAndSourceTest` (9), `MangaDiscoveryStageM3Test` (8), `MangaRestorationTest` (5, including `mangaRoutesStayOutsidePlaybackAndYtie`), `TasteRankIntegrationAndBenchmarkTest` (5), `StatisticsPresentationTest` (3), `ViewingIntelligenceExportTest` (2), `MangaReaderStageM3Test` (6). The M4 `Injekt`-scope isolation fixes now let `AnimeDetailsMetadataAndSourceTest` and `MangaDiscoveryStageM3Test` share one fork cleanly.
- **`:app:testDebugUnitTest --tests '*RecommendationQualityEvaluationTest*'` (1 suite, 14 passed, 0 failed, 0 skipped):** run on its own because one wall-clock assertion in that pre-existing suite is load-sensitive (see limitations).
- **Combined verified pass tally:** **452 executed unit/Robolectric tests across 44 suites (280 `:domain` + 57 `:source-api` + 101 combined `:app` + 14 isolated `RecommendationQualityEvaluationTest`), 0 failures, 0 errors, 0 skipped.**
- **Migration `147.sqm` (schema `147` → `148`):** a SQL fixture built from the `139` parent schema, upgraded through migrations `139`–`147`, reported `139: 10 tables` and `148: clean vs upgraded tables 49 49 set()` (identical table sets), `PRAGMA integrity_check` returning `ok`, no `PRAGMA foreign_key_check` rows, and preserved row values after close/reopen. No anime table was rewritten and no manga-progress table was touched.
- **Debug APK artifact:** `./gradlew :app:assembleDebug` from the committed M4.5G tree (the `-8400` suffix in `versionName` is the git commit count at build time, which stays stable across doc-only amends) finished `BUILD SUCCESSFUL in 1m 3s`. `app-arm64-v8a-debug.apk`: package `xyz.jmir.tachiyomi.mi.dev`, `versionCode 132`, `versionName 0.18.2.1-8400`, native code `arm64-v8a` only, 100,199,283 bytes. Signed with the debug key `CN=Android Debug` (certificate SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`), verified by `apksigner verify --print-certs`. APK SHA-256 `83d3e2e6813c836378e6ae68b40637b348c3fbc719bc763c7a1b73957dfe4cad`. Staged copy: `app/build/outputs/manga-m45/yakusoku-0.18.2.1-8400-m45-arm64-v8a-debug.apk` (gitignored, local only). This is a private debug build, not a distribution artifact.

## Verification limitations and carried risks

- **No native acceptance:** only a powered-off emulator was available during M4.5. Native DEX execution, real reader sampling, hardware rendering and TalkBack order remain open (`M1-02`, `M2-01..M2-03`, `M3-01`, `M3-02`, `M4-01`, `M4-02`, plus the new M4.5 reader checks). Nothing was re-troubled beyond confirming the device state.
- **Statistical engine only:** no learned model is trained, activated or claimed. The `ContinuousEvaluation` path still requires genuine labels.
- **Heuristic thresholds:** 750 ms sampling, ten-second engagement window, five-minute session boundary, `0.4`/`0.55` confidence/magnitude and 25% prior scaling are conservative defaults, not calibrated constants.
- **Pre-existing wall-clock assertion:** `RecommendationQualityEvaluationTest` `SCENARIO 09` failed once at `64.18 ms` against its `< 50 ms` budget while running inside a combined parallel suite and passed unchanged in isolation. Recommendation code was not modified in M4.5; this is the same class of timing variability tracked as #0083 and is not claimed as resolved.
- **Pre-existing open items preserved:** startup ANR investigations (#0052, #0056), D8 Kotlin metadata warnings (#0084), catalogue benchmark variability (#0083), hosted account sync (#0027) and Patch 01 device confirmation (#0085, #0086) remain open in [the release register](../design/cinematic-noir-evolution/RELEASE_ISSUES.md). No eager reading initialisation was added to anime startup.
- **Explicit non-goals preserved:** no manga cloud sync, no manga Adaptive Source Selection, no reader rewrite, no destructive anime data conversion, no sensitive-attribute inference, no remote push, no deploy and no real user-data mutation. M5 has not started.
