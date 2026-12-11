# Stage C report — Cinematic Discovery

## Status

Engineering implementation complete on Home, Explore, Search and Anime Details. Native visual acceptance remains pending: the Android API 37 emulator failed to boot, so no native screenshots or on-device interaction claims are made.

## Implementation

Stage C applies the Stage B Cinematic Noir v2 foundation to the four discovery surfaces. Work stayed inside existing routes, screen models and callbacks: no ranking, database, backend, sync, analytics-definition, privacy or navigation contract changed, and no new dependency was added.

### Home

- The existing data-backed hero, artwork selection, recommendation feeds and Continue Watching history are unchanged.
- Continue Watching landscape cards keep real title, episode label, progress track and elapsed/total time from `ContinueWatchingItem`; nothing is sample data.
- The card body now opens Anime Details (`openAnimeDetails`) instead of starting playback, and a visible, 48 dp minimum `Resume episode` action starts the existing `resumePlayback` path. Long press still reaches the existing context entry point.
- Recommendation contexts stay distinct through their existing headings (`Picked for your taste` / `Recommended for you`, `Seasonal highlights`, `New episodes`). Personalized explanations continue to come only from the field the ranking engine already populates.

### Explore

- The spotlight still uses the first ranked item, but is now labelled `Featured` rather than `Seasonal spotlight`; the fallback picture uses `CinematicArtworkFallback` so a missing banner no longer shows an empty box.
- The poster grid is labelled `Matches your taste` when the feed is personalized and `Curated picks` otherwise. Personalized copy is rendered only when `isPersonalized` and the item actually carries a non-blank explanation.
- Genre tiles derive from `DiscoveryDefaults.GENRES.take(6)` instead of a hardcoded list, keep the existing `onGenreClick` callback and gain a restrained three-step surface tint plus a 56 dp minimum tile height.
- Short feeds no longer repeat the featured anime: the poster grid and the ranked list both draw from `items` with the spotlight removed, so a five-item feed produces one spotlight plus four unique picks instead of duplicated cards.
- The trailing ranked list is titled `More recommendations` and keeps its per-position impression attribution; its visible rank numbers now continue the featured (1) and grid (2–7) order instead of restarting at 1.
- The placeholder is decorative only: it is cleared from the accessibility tree, so the loaded artwork's own title description is the single announced label and a failed image no longer leaves an empty box.

### Search

- Query, recent searches, suggestions, sorting, filter sheet, result rows and loading/error/empty handling are untouched.
- Quick filter chips and removable active-filter chips moved from a fixed 32 dp height to a 48 dp minimum, including the per-filter remove target and `Clear all`. The clear-query callback, filter persistence and privacy behavior are unchanged.

### Anime Details

- The cinematic backdrop stays and grows slightly (290→340 dp phone, 340→360 dp tablet) to keep the compact composition legible.
- Compact width now places the canonical poster (68 dp, 2:3) beside the title using `CinematicPosterCard`, so title and poster are co-present as the refinement plan requires. The poster opens the existing cover action.
- The current-source row gains a 56 dp minimum hit area without altering source matching, pending-source confirmation or the Phase 5 "Correct entry selected" behavior.
- Synopsis expansion, episode rows, watched/partial state, sorting/filter/swipe actions, tracking, library, favourite and playback routing are unchanged.

## Motion and attribution

- Motion continues through the Stage B primitives (`cinematicPressFeedback`, reduced-motion aware animation gates). No new animation family, autoplay or auto-advancing carousel was introduced.
- Recommendation impressions still fire from the same call sites with the same item and ranked position; grouping changes in Explore do not add or duplicate `onItemDisplayed` invocations because the `LaunchedEffect` keys are the item IDs and each item renders in one section.
- Artwork continues to use canonical anime identity and the existing Coil pipeline, so shared-element/poster transitions keep a stable key.

## Functional preservation inventory

| Screen | Preserved capabilities | Stage C change |
|---|---|---|
| Home | Statistical TasteRank output, recommendation contexts and explanations, attribution callbacks, library eligibility, history and playback state | Continue Watching card opens Details; resume happens only through the explicit 48 dp CTA |
| Explore | Supported catalog categories, genres, seasonal/studio filters, exclusions, pagination and recommendation attribution | Honest section labels, no repeated spotlight item, artwork fallback, evidence-backed explanations, derived genre tiles |
| Search | Route query, privacy behavior, recent searches, suggestions, filters, sorting, result list and loading/error states | 48 dp minimum quick and removable filter targets |
| Anime Details | Canonical identity, AniList/custom artwork, source selection and matching, seasons, episodes, tracking, library, favourite and playback routing | Compact poster/title row and 56 dp source action target |

## Files changed

- `app/src/main/java/eu/kanade/presentation/home/HomeComponents.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeTab.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/discovery/DiscoveryComponents.kt`
- `app/src/main/java/eu/kanade/presentation/search/ActiveFiltersRow.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/search/SearchTab.kt`
- `app/src/main/java/eu/kanade/presentation/entries/anime/components/AnimeInfoHeader.kt`
- `app/src/main/java/eu/kanade/presentation/entries/anime/AnimeScreen.kt`
- `app/src/test/java/eu/kanade/presentation/home/ContinueWatchingCardTest.kt` (new)

## Verification

Focused Gradle run (`:app:compileDebugKotlin` plus six test classes), BUILD SUCCESSFUL in 7m 29s:

| Class | Tests passed |
|---|---|
| `HomeScreenModelTest` | 25 |
| `SearchScreenModelTest` | 16 |
| `DiscoveryScreenModelTest` | 14 |
| `AnimeDetailsMetadataAndSourceTest` | 9 |
| `AnimeDetailsTabRegressionTest` | 6 |
| `ContinueWatchingCardTest` (new) | 1 |
| **Total** | **71 passed, 0 failed** |

`ContinueWatchingCardTest` asserts the card body opens Anime Details while the visible `Resume episode` button independently starts playback.

Signed ARM64 debug APK (`:app:assembleDebug`, BUILD SUCCESSFUL in 3m 12s):

- Path: `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk` (96 MB, `native-code: arm64-v8a` only)
- Package: `xyz.jmir.tachiyomi.mi.dev`, versionCode 132, versionName 0.18.2.1-8346, targetSdk 36
- Signing: `apksigner verify` passes; signer `CN=Android Debug` (Android debug keystore), cert SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`
- SHA-256: `2b8086a4c7f225ddcf1e64c0a3ffb89ded26729a65ef6dbbc60d9b6d26c6f7bb`

Native verification attempted on `Medium_Phone_API_37.0` (Android API 37). `device_open` returned `The simulator or emulator could not start`; the emulator process exited with code 1 before coming online, including after a device refresh. Required native checks that remain open: populated and loading/empty Home, Continue Watching, Explore, filtered Search, Details initial/scrolled, source selection and episode rows, plus compact, landscape, expanded-width and large-font layouts. Compilation and Compose tests are treated as engineering evidence only, not visual acceptance.

## Deviations

- No approved concept was changed and no Stage D work started.
- Native visual and accessibility inspection remain unverified because emulator boot failed; nothing in this report claims rendered fidelity.
- Stage C intentionally did not rebuild the hero, filter sheet, result rows or episode list beyond the documented corrections; those already met the refinement contract and further churn would have risked the preserved contracts.
