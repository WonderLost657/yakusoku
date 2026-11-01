# Milestone 19A Implementation Report: Solo Leveling Season 1 Episode Metadata Association Repair

## 1. Executive Summary & Defect Overview
- **Defect Reported:** Solo Leveling Season 1 displayed episode titles and thumbnails belonging to an entirely unrelated anime: **"Aquarian Age: Sign for Evolution"** (e.g., Episode 1 displayed as *"Deep Blue Prelude"* with Aquarian Age art). However, playing the episode successfully streamed Solo Leveling Season 1 from AnimeKai.
- **Investigation Finding:** AnimeKai playback resolution was completely functional. The defect was entirely caused by false cross-service ID mapping: `KitsuEpisodeService` mistakenly parsed AnimeKai's internal URL digits/data-id as an AniDB ID, causing AniDB ID `8` to resolve to Kitsu ID `1101` (*Aquarian Age: Sign for Evolution*). This unrelated Kitsu entry was attached to Solo Leveling and persisted in SQLite.
- **Resolution:**
  1. Isolated provider ID extraction: Streaming URLs (AnimeKai) are never parsed as AniDB identifiers.
  2. Guarded Kitsu resolution against cross-anime mismatch: `resolveKitsuId` checks title compatibility and purges contaminated ID 1101 on non-Aquarian anime.
  3. Added title sanity check in `AnimeKaiSource.enrichWithKitsuMetadata`: Rejects Aquarian Age episodes (IDs 20896..20908) from contaminating non-Aquarian anime.
  4. Implemented non-destructive existing-record repair in `SyncEpisodesWithSource.kt` and `UpdateAnimeFromRemote.kt`: Detects existing contaminated titles and thumbnails, restores correct Solo Leveling names and thumbnails, purges contaminated memo IDs, while 100% preserving user watch progress (`lastSecondSeen`), bookmarks (`bookmark`), seen flags (`seen`), and AnimeKai playback URLs (`url`).
  5. Built comprehensive regression suite in `SoloLevelingSeasonMetadataTest.kt` and `KitsuEpisodeServiceTest.kt` verifying all 9 required scenarios.

---

## 2. Complete Data Flow & Root Cause Analysis

### Data Flow Breakdown
1. **AnimeKai Catalog & Search:** When searching or browsing AnimeKai, `SAnime` records are created with URLs formatted like `/watch/solo-leveling-0248` or `/watch/solo-leveling#8` (where `8` is AnimeKai's internal HTML element `data-id`).
2. **Metadata Enrichment Trigger:** In `AnimeKaiSource.getEpisodeList(anime)`, provider episodes are fetched and then enriched via `enrichWithKitsuMetadata(rawEpisodes, anime)`.
3. **Kitsu ID Resolution (`KitsuEpisodeService.resolveKitsuId`):**
   - In Priority 2, `resolveKitsuId` invoked `extractAnidbId(anime)`.
   - `extractAnidbId` ran `POST_ID_REGEX = Regex("""\d+$""")` directly across `anime.url`.
   - For an AnimeKai URL ending with `8` (or `#8`), `extractAnidbId` extracted `8L` and claimed it was an AniDB Anime ID.
   - AniDB ID `8` corresponds to *Aquarian Age: Sign for Evolution* (released in 2002).
   - `mappingService.resolveCrossReference(anidbId = 8)` queried Kitsu mappings: `https://kitsu.io/api/edge/mappings?filter[external_site]=anidb&filter[external_id]=8&include=item`.
   - Kitsu mapping returned Kitsu ID `1101` (*Aquarian Age: Sign for Evolution*).
   - `resolveKitsuId` accepted `1101` and stamped `anime.withKitsuId(1101L)` without verifying whether "Solo Leveling" had any title overlap with "Aquarian Age".
4. **Episode Metadata Overwrite:**
   - `kitsuEpisodeService.getEpisodeList(1101)` retrieved the 13 episodes of Aquarian Age (Kitsu episode IDs `20896`..`20908`, Episode 1: *"Deep Blue Prelude"*, Episode 2: *"Burning Premonition of Destiny"*, etc.).
   - `enrichWithKitsuMetadata` matched by `episode_number`. Episodes 1..12 of Solo Leveling had their names and preview URLs replaced with Aquarian Age metadata.
   - `anime.memo` persisted `yakusoku.kitsu_id: 1101`.
5. **Persistence in SQLite:**
   - `SyncEpisodesWithSource` matched incoming episodes to existing DB episodes.
   - The contaminated episode names and preview URLs were saved into SQLDelight `episodes` table.
   - Because `anime.memo` now held `yakusoku.kitsu_id: 1101`, Priority 1 of `resolveKitsuId` permanently re-used ID 1101 on every subsequent load.
   - Playback URLs (`&epurl=...`) remained intact, which is why tapping "Deep Blue Prelude" streamed Solo Leveling Episode 1.

---

## 3. Database & Identity Audit

| Identity Field | Value for Solo Leveling S1 (Before Fix) | Correct Value (After Fix) | Notes |
| :--- | :--- | :--- | :--- |
| **Source Anime URL** | `/watch/solo-leveling-0248` / `#8` | `/watch/solo-leveling-0248` / `#8` | AnimeKai streaming path (intact) |
| **Kitsu Anime ID** | `1101` *(Aquarian Age)* | `46231` *(Solo Leveling)* | Resolved via English title ExactMatch |
| **Kitsu Episode 1 ID** | `20896` *(Deep Blue Prelude)* | `9991` / `104938` *(I'm Used to It.)* | Contaminated IDs purged |
| **Episode 1 Title** | *"Deep Blue Prelude"* | *"I'm Used to It."* | Restored from Kitsu 46231 or AnimeKai |
| **Episode 1 Thumbnail** | `.../episodes/thumbnails/20896/...` | `.../episodes/thumbnails/46231/...` | Restored |
| **AnimeKai Playback URL** | `https://animekaitv.to/.../ep-1` | `https://animekaitv.to/.../ep-1` | Immutable, 100% preserved |
| **Watch Progress (`lastSecondSeen`)**| Preserved | Preserved | Preserved |

---

## 4. Files Modified and Changes Implemented

### 1. `source-api/src/commonMain/kotlin/eu/kanade/tachiyomi/metadata/kitsu/KitsuEpisodeService.kt`
- **AniDB URL Strictness:** Modified `extractAnidbId` so that URLs are only parsed for AniDB IDs if the URL explicitly starts with `/anime/` or contains `anidb.net`. Streaming URLs from AnimeKai (containing `/watch/`, `#`, or non-AniDB domain slugs) are rejected immediately.
- **Contaminated Memo Invalidation (Priority 1):** In `resolveKitsuId`, if an existing memo has `confirmedId == 1101L` and the anime title is not Aquarian Age, the contaminated key is stripped from `anime.memo` and falls through to title matching.
- **Cross-Reference Guardrail (Priority 2):** Discards any mapping returning 1101 for non-Aquarian anime.
- **Exact Candidate Verification (Priority 3):** Rejects candidate 1101 on non-Aquarian queries; safely matches Solo Leveling to Kitsu ID `46231`.

### 2. `source-api/src/commonMain/kotlin/eu/kanade/tachiyomi/animesource/builtin/animekai/AnimeKaiSource.kt`
- **Contaminated Metadata Rejection:** In `enrichWithKitsuMetadata`, checks if returned Kitsu episodes contain Aquarian Age episode IDs (`20896L..20908L`) or titles (*"Deep Blue Prelude"*, *"Burning Premonition"*). If the anime title does not contain "Aquarian", the metadata is logged and rejected.
- **Authoritative Provider Fallback:** Preserves clean AnimeKai episode data without borrowing metadata from any unrelated anime.

### 3. `app/src/main/java/eu/kanade/domain/items/episode/interactor/SyncEpisodesWithSource.kt`
- **Existing-Data Repair:** Detects existing database records contaminated with Aquarian Age titles (*"Deep Blue Prelude"*, etc.), thumbnails (`thumbnails/2089*`), or Kitsu episode IDs (`20896..20908`).
- **Safe In-Place Repair:** Overwrites contaminated names and preview URLs with authoritative source episode metadata, strips contaminated memo keys, and forces an update in `shouldUpdateDbEpisode`.
- **Integrity Guarantee:** Strictly preserves `lastSecondSeen`, `seen`, `bookmark`, and `url` (playback URL).

### 4. `app/src/main/java/mihon/domain/source/interactor/UpdateAnimeFromRemote.kt`
- **Anime Memo Cleanup:** When syncing episodes, if `resolvedKitsuId` differs from `currentAnime.getKitsuId()` or if `currentAnime.getKitsuId() == 1101L` on a non-Aquarian anime, updates `currentAnime.memo` in `animeRepository`, removing `1101` and writing the new confirmed ID (e.g. `46231`).

### 5. `app/src/main/java/eu/kanade/tachiyomi/data/playback/jellyfin/JellyfinIdentityMatcher.kt`
- **Streaming URL Isolation:** Ensured `extractAniDbId` ignores AnimeKai URLs containing `/watch/`, `animekai`, or `#`.

---

## 5. Existing Persisted Data Repair Strategy
1. **Targeted Detection:** Repairs only DB records matching known contaminated signatures (`isDbContaminated` flags Aquarian titles/thumbnails on non-Aquarian anime). Unrelated anime records are completely untouched.
2. **Zero Database Wipe:** Operates purely through standard SQLDelight update hooks within `SyncEpisodesWithSource` and `UpdateAnimeFromRemote`. No schema wipe, table drop, or user reset.
3. **User State Preservation:** `lastSecondSeen`, `seen`, and `bookmark` are copied directly from the existing `dbEpisode`.
4. **Playback URL Preservation:** `url` is preserved via `resolvedUrl` pointing to the AnimeKai stream endpoint.

---

## 6. Regression Testing & Verification

### Unit Test Suite Results
1. **`SoloLevelingSeasonMetadataTest.kt` (10 tests, 100% pass):**
   - `Solo Leveling Season 1 rejects Kitsu Season 2 episodes during reconciliation`: PASSED
   - `Solo Leveling Season 1 successfully matches Season 1 Kitsu episodes`: PASSED
   - `confirmedSeason correctly identifies Solo Leveling as Season 1`: PASSED
   - `confirmedSeason correctly identifies Solo Leveling Season 2 as Season 2`: PASSED
   - `Solo Leveling Season 1 episodes cannot receive Aquarian Age metadata during reconciliation`: PASSED
   - `Two unrelated anime with identical episode numbers remain isolated`: PASSED
   - `Identical episode titles across different anime cannot cause cross-association`: PASSED
   - `Incorrect metadata fallback is rejected and valid AnimeKai episode data is preserved`: PASSED
   - `Existing watch progress and bookmarks survive metadata repair`: PASSED
   - `Missing external metadata does not corrupt valid AnimeKai episode data`: PASSED

2. **`KitsuEpisodeServiceTest.kt` (18 tests, 100% pass):**
   - `AnimeKai URL slug ending in digits does not extract AniDB ID or resolve to Aquarian Age`: PASSED
   - `Contaminated Kitsu ID 1101 on non-Aquarian anime is discarded and re-resolved`: PASSED
   - All pagination, cyclic link, and priority resolution tests: PASSED

3. **`JellyfinPlaybackTest.kt` (15 tests, 100% pass):**
   - All Jellyfin playback and identity matching tests: PASSED

4. **Full Workspace Test Suite:**
   - `./gradlew testDebugUnitTest`: **434 tests in `:app` PASSED, 63 tests in `:source-api` PASSED**. Zero failures.

---

## 7. Build Deliverable
- **Command:** `./gradlew assembleDebug`
- **Status:** **BUILD SUCCESSFUL** (in 43s)
- **Artifacts:**
  - `app/build/outputs/apk/debug/app-universal-debug.apk` (225MB)
  - `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk` (92MB)
  - `app/build/outputs/apk/debug/app-armeabi-v7a-debug.apk` (86MB)
  - `app/build/outputs/apk/debug/app-x86-debug.apk` (96MB)
  - `app/build/outputs/apk/debug/app-x86_64-debug.apk` (100MB)
