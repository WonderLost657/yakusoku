# Media architecture

UiPreferences.mediaMode stores ANIME or MANGA in the active profile. Existing installs default to Anime and retain StartScreen. HomeScreen.MediaNavigator wraps one Voyager TabNavigator with its existing HomeTabs key. Each mode keeps a saveable destination, including SearchTab arguments. A cold launch uses the saved mode and that mode's start destination. In-session tab state uses CinematicTabContent and Voyager screen keys.

| Position | Anime | Manga |
|---|---|---|
| Home | HomeTab | MangaHomeTab (`MangaHomeScreenModel`), Continue Reading, local/source collections, and 1-tap `MangaReadingHistoryScreen` |
| Explore | DiscoveryTab | MangaExploreTab, sources and global search |
| Library | AnimeLibraryTab | MangaLibraryTab |
| Fourth | ScheduleTab | MangaUpdatesTab |
| You | MoreTab | Same MoreTab |

Selector radio choices use CinematicTokens and at least 48 dp height. Compact layouts use the bar area and expanded layouts use the rail. Existing transitions and reduced-motion behavior remain. Search, details and the reader use existing pushed screens or activities. Back handles anime search first and otherwise returns to the active start tab. Child selection and search handlers retain priority. Deep links for explicit search continue on the parent navigator. Manga library IDs push MangaScreen. The old updates notification action still opens Schedule. New manga notifications have their own action.

Library display, category index, columns, filters, badges, catalogue display, result filtering and refresh timestamp use media-specific keys. The selector does not copy library data. Search queries and scroll are owned by the destination's screen model and saveable Compose state. Durable restoration of every pushed search after process death is outside M1.

## Identity and event contracts

Treat a database key as (profile slot, media, table, row). Source-local identity includes media, source ID and source URL. Source ID zero can occur on both sides. Never resolve manga via anime canonical IDs, playback editions or episode queries. Chapters reference mangas. Episodes reference anime. The reader does not invoke MPV or YTIE. HomeScreen skips YTIE tab transitions for Manga, including You, and skips unknown destinations. No new collection.

M5 should match a provider only with verified source identity, work identity, language, edition, chapter number, volume and scanlator where available. Reject ambiguous numbering, specials and mismatched translations. Keep manual choice and explicit preferences authoritative. Candidate success requires a decoded visible page associated with the intended chapter and actual reading engagement. Deduplicate by reading session. Exclude search, metadata fetches, preloads, retries, failures, imported history and incognito sessions. Define thresholds and consent before collection. Keep the evidence separate from MEDIA_LOADED and playback session IDs.

M4.5 extends [YTIE](UNIFIED_TASTE_INTELLIGENCE_ARCHITECTURE.md) through source-local manga metadata and [visible reading observations](READING_BEHAVIOURAL_CONTRACT.md). The [projection](CROSS_MEDIA_PREFERENCE_MODEL.md) is opt-in and transient. Keep reading and playback IDs, metrics and evaluation separate. M7 requires a separate ownership, conflict and migration design.

## M2 package boundary

The Hub switches between separate anime and manga managers. Manga Explore opens its Manga tab. The manga manager starts on first use. The active profile provides repository and package approvals, disabled IDs, pins and languages. Android installs packages device-wide. Source settings managed by the manga API resolve portable manga_source_ID keys within the active slot. See [extension security](MANGA_EXTENSION_SECURITY.md) for limits.

CatalogueSource supplies Explore, source paging and global search. Manga Details and updates reuse the existing chapter repository. ChapterLoader selects HttpPageLoader for HTTP providers and keeps the local directory, archive and EPUB paths. Disabling or losing a package does not delete titles, chapters or progress. No new media identity, recommendation, synchronization or playback event path was added.

## M3 discovery and reader boundaries

`MangaHomeScreenModel` builds Continue Reading locally from `GetMangaHistory`, `GetChapter`, and `GetNextChapters` without anime recommendations or fabricated totals/percentages, and skips online catalogue fetches unless online sources are enabled (`max 3` sources, `Semaphore(2)`, `15 s` timeout). `MangaSearchScreenModel` cancels requests on `screenModelScope` and exposes per-source retry while staying separate from anime search. `ReaderViewModel` fences rapid chapter switches with `chapterLoadGeneration`, preserves current page across reading-mode/orientation switches without overriding incognito isolation, and classifies chapter failures into in-reader `ReaderChapterError` recovery states without invoking MPV or YTIE.

## M5 adaptive selection and notification isolation

- Shared ranker (`AdaptiveSourceRanker`) scores candidates using deduplicated `ENGAGED` manga sessions from `ReadingStore.successfulSourceUsageStats()`, keeping anime playback stats and manga reading stats completely separate.
- `MangaScreenModel` resolves alternate providers (`M2`) non-destructively via `CanonicalMangaMatcher` and `resolveNonDestructiveSourceManga` so primary `Manga` (`M1`), library membership, categories, and chapter progress stay intact without automatic cross-source chapter number merging.
- `NotificationReceiver`, `ReaderActivity`, `PlayerActivity`, and `MainActivity` verify `EXTRA_PROFILE_SLOT` when present so stale notifications cannot open or mutate another profile's records. See [MANGA_ADAPTIVE_SOURCE_SELECTION.md](MANGA_ADAPTIVE_SOURCE_SELECTION.md).

## Repair 01 · Canonical discovery

Manga Home and Explore share a lazy MangaCatalogRepository and the existing injected AnilistMetadataService. Explore uses an overview, section grids, region and genre filters, and debounced AniList search. Sources opens the existing manga sources tab and its provider-specific search. No extension lookup runs for catalogue cards.

An AniList work has a positive catalogue ID. TasteRank keys use the manga namespace. CatalogueDetails reads cached metadata before attempting any source search. It uses the M5 ranker and verified aliases for a selected work, with up to three automatic attempts and eight seconds per source. Manual choices are scoped to the profile and catalogue ID. Automatic lookup requires the preference, active reading consent and normal browsing. A successful lookup offers a separate chapter action. Only that action resolves a real source URL and ID through NetworkToLocalManga. Reader routing, categories and progress stay source-specific.

Save to Library uses a profile preference containing only the catalogue ID and display title. Saved catalogue titles appear separately in Manga Library. They do not enter updates, tracker sync or the chapter database. Saving a title does not subscribe to a translation. The existing manga favorite contract requires a source and URL. The manga database migration from 33 to 34 only adds extension JSON memo to manga and chapter rows. Existing rows default to empty objects. The backup fields are additive.

Ranking projects the existing ReadingStore profile. The feed excludes saved catalogue IDs and library title matches from personalized picks. Only matches with a positive feature explanation appear there. Ordinary sections are editorial. No fictitious source is used to record impressions or reading sessions for metadata-only works. Source-local evaluation continues on its existing surfaces.
