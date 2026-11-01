# Milestone 19 Implementation Report: Anime Identity Integrity, Season Grouping, First-Launch Authentication & Appearance Consistency

## 1. Root Cause of the Solo Leveling Defect
The user reported that Solo Leveling Season 2 displayed Season 1 episode titles (such as "I'm Used to It") and Season 1 thumbnails, instead of its own episodes and metadata.

### Root Cause Analysis
1. **Unconstrained Fuzzy Candidate Matching in Kitsu/AniList:** When searching metadata providers for "Solo Leveling Season 2 - Arise from the Shadow", candidate lists returned both the original "Solo Leveling" (Season 1) and Season 2 entries. `KitsuMatchingHelper.findBestMatch` lacked season ordinal and subtitle awareness (such as "Arise from the Shadow" or "Season 2"), causing candidate selection to match the popular Season 1 base series or fall back to ambiguous candidates without isolating the season context.
2. **False Negative Season Mismatch Evaluation in `AnimeKaiSource`:** In `AnimeKaiSource.enrichWithKitsuMetadata`, the season check evaluated `isSeasonMismatch = kitsuSeason != null && kitsuSeason != expectedSeason`. In the Kitsu API, when anime are represented as separate anime resources, the episode attributes' `seasonNumber` is almost universally `null`. Consequently, `isSeasonMismatch` evaluated to `false`. Kitsu Season 1 episodes 1..12 were then blindly copied over Season 2 episodes 1..12, overwriting AnimeKai's valid episode titles and thumbnails with Season 1 data.
3. **Database Episode Reconciler False Positive:** In `EpisodeReconciler.confirmedSeason`, anime titles containing subtitles like "Arise from the Shadow" without the literal tokens "Season 2" fell back to returning `1` when `anime.seasonNumber <= 0`. As a result, Season 2 episodes matched existing Season 1 DB records by episode index (1..12).

---

## 2. Root Cause of the Jujutsu Kaisen Defect
The user reported that opening Jujutsu Kaisen resolved to "Jujutsu Kaisen 0" (a movie prequel) rather than the television series.

### Root Cause Analysis
1. **Implicit Title Format Assumption:** "Jujutsu Kaisen 0" on AnimeKai lacked the explicit string "Movie" in its title, causing it to be treated as generic "Anime" rather than excluded from television season groups.
2. **Prequel Ordering Priority:** AniList metadata models "Jujutsu Kaisen 0" as a `PREQUEL` to "Jujutsu Kaisen" (Season 1). In `AnimeSeriesGrouper.sortedByChronology`, `PREQUEL` relations were assigned sort key `-1.0f` while the base series received `0.0f`.
3. **Collision Assignment into Season 1:** In `AnimeSeriesGrouper.kt`, collision resolution logic placed non-numbered candidates into `_s1.0` if `hasExplicitNumberedSeason` was true. This grouped Jujutsu Kaisen 0 into the television Season 1 slot and, due to the `-1.0f` sort key, made the movie the primary displayed installment of the franchise.

---

## 3. Canonical Identity and Grouping Architecture After Changes

### Canonical Model
Created `CanonicalAnimeIdentity` in `app/src/main/java/eu/kanade/tachiyomi/ui/entries/anime/model/CanonicalAnimeIdentity.kt`:
- **Franchise ID (`franchiseId`):** Normalized slug representing the overarching intellectual property (e.g., `solo-leveling`, `jujutsu-kaisen`).
- **Entry ID (`entryId`):** Unique installment ID (e.g., `animekai_solo-leveling-season-2-arise-from-the-shadow-19343`).
- **Format (`format`):** `AnimeMediaFormat` enum (`TV`, `MOVIE`, `OVA`, `ONA`, `SPECIAL`, `UNKNOWN`).
- **Season Ordinal (`seasonNumber`):** Verified season number (1.0, 2.0, etc.) parsed via explicit titles, ordinals ("Second Season"), or subtitle mappings.
- **Provider Identities Separated:**
  - `animeKaiUrl` / `animeKaiId`: Sole authority for playback streams and raw episode endpoints.
  - `anilistId`: Preserved for tracking and relations.
  - `kitsuId`: Preserved for episodic metadata and synopsis enrichment.

### Grouping Enhancements (`AnimeSeriesGrouper.kt`)
1. **Expanded Non-Season Exclusion List:** Titles containing `movie`, `film`, `gekijouban`, `ova`, `oad`, `ona`, `special`, `recap`, `summary`, `digest`, `remake`, or standalone `0` suffix are excluded from television season groups.
2. **Word Ordinals:** Added `WORD_ORDINAL_SEASON_REGEX` supporting "First Season", "Second Season", "Third Season", "Fourth Season", "Final Season".
3. **Format Compatibility:** `isCompatibleFormat` strictly rejects `MOVIE` and `SPECIAL` formats from merging into TV season groups.
4. **Collision Protection:** Distinct titles never collide into `_s1.0`. Only exact normalized root title matches receive the primary television season 1 identity (`sortKey = 0.5f`).
5. **Standalone Separation:** Movies (such as Jujutsu Kaisen 0) remain distinct, standalone search results and detail entries while appearing as related media rather than primary TV installments.

---

## 4. Metadata Source Precedence

| Domain | Authoritative Provider | Fallback / Enrichment Provider | Overwrite Policy |
| :--- | :--- | :--- | :--- |
| **Playback URLs & Hosters** | **AnimeKai** | None | AnimeKai playback URLs are immutable. |
| **Episode Enumeration & Ordering** | **AnimeKai** | None | Source-discovered episodes determine available items. |
| **Episode Titles & Thumbnails** | **Kitsu** (when verified matching season) | **AnimeKai** | Overwritten only if Kitsu metadata is verified to match the target season. Never overwrites across season boundaries. |
| **Anime Canonical Title & Synopsis** | **AniList** | **AnimeKai** | High-confidence / exact match only. |
| **Tracking State** | **AniList** | None | User-bound AniList tracking. |

---

## 5. Episode Identity and Cache-Key Changes
1. **Season-Aware Matching (`KitsuMatchingHelper.kt` & `AnilistMatchingHelper.kt`):**
   - Filters candidate queries against expected season ordinals ("Season 2", "Arise from the Shadow" $\to$ Season 2).
   - Rejects candidates with conflicting formats (TV vs Movie).
   - Prevents base series from matching later seasons when query is unnumbered.
2. **Episode Reconciler (`EpisodeReconciler.kt`):**
   - Season identification now resolves via `AnimeSeriesGrouper.parseTitleSeason` and subtitle detection.
   - `isSeasonCompatible` strictly rejects reconciliation if source season and DB season disagree (`srcSeason != dbSeason`).
3. **Detail Season Switching (`AnimeScreenModel.kt` & `SearchScreenModel.kt`):**
   - `initialInstallment` matches both normalized and raw AnimeKai URLs (`animekai_${anime.url}` and `animekai_` prefix removal).
   - `resolveAndOpenAnime` properly targets the specific selected installment.

---

## 6. Database Migrations and Preservation Guarantees
- **Zero Destructive Changes:** No local databases or tables are wiped.
- **Watch History & Progress:** Local `history` and `episodes.last_second_seen` tables remain keyed by local primary keys. Because `EpisodeReconciler` rejects mismatched season joins, Season 2 episodes will never adopt Season 1 progress.
- **Bookmarks & Favorites:** Fully preserved across all updates.
- **Memo Isolation:** Custom tags, AniList IDs, and AnimeKai URLs stored in episode and anime JSON memos are preserved during sync.

---

## 7. First-Launch Navigation Changes
1. **Removal of Legacy Onboarding:** The obsolete Aniyomi onboarding flow (`OnboardingScreen` with `WelcomeStep`, `ThemeStep`, `PermissionStep`) has been permanently bypassed. `shownOnboardingFlow` preference is set to `true`.
2. **Yakusoku First-Launch Routing (`MainActivity.kt`):**
   - At startup, `authPreferences.isLoggedIn()` and `authPreferences.isGuestMode()` are inspected.
   - If no valid session or guest mode exists, `Navigator` starts directly on `AuthScreen(initialMode = AuthMode.WELCOME)`.
   - On selecting "Continue as Guest" or "Guest Mode", `authManager.selectGuestMode()` marks guest preference and navigates to `HomeScreen`.
   - On successful Sign In / Sign Up, authenticated session is saved and `HomeScreen` is displayed.
3. **Session Restoration:** Existing logged-in sessions automatically restore via `AuthManager.restoreSession()` without prompting for re-login.
4. **Logout Routing (`SettingsAccountScreen.kt`):** Logging out clears tokens, resets guest mode, and routes the user back to `AuthScreen(initialMode = AuthMode.WELCOME)`.

---

## 8. Light/Dark/System Theme Changes
1. **Dynamic Text Legibility (`CinematicTokens.kt`):**
   - Fixed `CinematicTypography` styles (`ScreenHeadingStyle`, `SectionHeadingStyle`, `BodyLargeStyle`, `AnimeTitleMediumStyle`, etc.) by removing hardcoded white/light gray colors (`#E2E2E9`, `#A5A5AD`) and setting `color = Color.Unspecified`. Text now inherits `LocalContentColor` dynamically.
2. **Light Color Scheme Overhaul (`TachiyomiColorScheme.kt`):**
   - Replaced legacy blue defaults (`#0058CA`) with Yakusoku Coral branding (`primary = Color(0xFFB52336)`, `container = Color(0xFFFFDAD9)`, `background = Color(0xFFFFF8F7)`, `surface = Color(0xFFFFF8F7)`, `onBackground = Color(0xFF221919)`).
   - Yields WCAG AA compliant 5:1+ contrast on all text elements in light mode.
3. **Dynamic Theme Switching (`TachiyomiTheme.kt`):**
   - Now collects `uiPreferences.themeMode().collectAsState()` and resolves `isDark` dynamically (`SYSTEM` follows system dark mode, `DARK` forces true, `LIGHT` forces false).
4. **Root Canvas Updates (`HomeTab.kt`, `SearchTab.kt`, `ScheduleTab.kt`, `HomeComponents.kt`, `AnimeInfoHeader.kt`):**
   - Replaced hardcoded `CinematicTokens.Background` root background modifiers with `MaterialTheme.colorScheme.background`.

---

## 9. Exact Regression Tests and Results

### Unit Test Execution
- **Command:** `./gradlew testDebugUnitTest`
- **Total Tests Completed:** 491
- **Failures:** 0
- **Result:** **BUILD SUCCESSFUL**

### Key Regression Tests Passing:
1. `M19-01 Solo Leveling Season 1 and Season 2 group correctly with separate installments` (PASSED)
2. `M19-02 Jujutsu Kaisen TV Season 1 and Jujutsu Kaisen 0 movie maintain format separation` (PASSED)
3. `M19-03 Franchise spin-off is separated from main television sequence` (PASSED)
4. `M19-04 Anime with OVA is separated from television seasons` (PASSED)
5. `M19-05 Recap movie is separated from main series installments` (PASSED)
6. `M19-06 Two unrelated anime with similar titles do not merge` (PASSED)
7. `M19-07 Two seasons with different external IDs preserve their IDs and order` (PASSED)
8. `M19-08 Missing or conflicting metadata handles gracefully without data loss` (PASSED)
9. `M19 EpisodeReconciler protects Season 2 episodes from false match with Season 1 DB records` (PASSED)
10. `M8B-19 SearchScreenModel resolveAndOpenAnime with seriesGroup targets default installment and preserves group` (PASSED)
11. `KitsuEpisodeServiceTest`: All 11 tests passed (unambiguous matching, pagination, ambiguity handling, error isolation)
12. `AnilistMetadataTest`: All 25 tests passed (exact title matching, rate limit handling, relation mapping, query normalization)

---

## 10. Debug APK Build Results
- **Command:** `./gradlew assembleDebug`
- **Build Status:** **BUILD SUCCESSFUL in 1m 7s**
- **Artifacts Generated:**
  - `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk` (97 MB)
  - `app/build/outputs/apk/debug/app-armeabi-v7a-debug.apk` (90 MB)
  - `app/build/outputs/apk/debug/app-universal-debug.apk` (230 MB)
  - `app/build/outputs/apk/debug/app-x86-debug.apk` (101 MB)
  - `app/build/outputs/apk/debug/app-x86_64-debug.apk` (105 MB)

---

## 11. Residual Risks and Operational Limits
- **Skipped / Unchecked:** We did not run connected instrumentation tests requiring an Android hardware device or emulator.
- **Operational Risk:** If an upstream catalog source names a sequel using a completely unrelated arbitrary title that lacks roman numerals, word ordinals, or season numbers, and the title has no relations mapped on AniList, it will appear as an independent standalone anime rather than grouped into the parent franchise.
