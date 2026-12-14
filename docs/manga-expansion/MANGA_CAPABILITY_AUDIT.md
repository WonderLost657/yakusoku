# Manga capability audit through M2

Baseline `e9123faad`. Reachable means application wiring exists. Device acceptance is separate. Paths below use the Kotlin file name under the indicated module. See [M1 verification](STAGE_M1_REPORT.md) and [M2 verification](STAGE_M2_REPORT.md).

History explains the gaps. `9196745d8` restricted AndroidMangaSourceManager to local content. Milestone 5E retired third-party discovery. The loader and extension UI disappeared in subsequent history (`1ca9a94b6`, `6f4906ddc`). `4b2b83014` rebuilt navigation and stripped download surfaces. M1 restored manga destinations and M2 restores package management. The manga SQL history predates those UI changes.

| Capability | Baseline classification | Evidence and current result |
|---|---|---|
| Models and repositories | Fully implemented and reachable | Domain Manga, MangaCover, Chapter and LibraryManga. DomainModule binds MangaRepositoryImpl, ChapterRepositoryImpl, MangaCategoryRepositoryImpl and history, source, update and tracking repositories. |
| Source API | Fully implemented and reachable | source-api MangaSource, CatalogueSource, HttpSource and ParsedHttpSource retain details, chapters, pages and search contracts. LocalMangaSource remains available alongside explicitly trusted extensions. |
| Extension management | Disabled | M2 restores opt-in HTTPS indexes, package and signer checks, explicit trust, disable, update and removal. Historical repository rows require approval. |
| APK loader and manga extension hub | Removed | M2 adapts Aniyomi 97414446b for Android-installed 1.4 and 1.5 packages, with a separate Manga tab in Extension Hub. See [security](MANGA_EXTENSION_SECURITY.md). |
| Online catalogue and page delivery | Disabled | M2 connects trusted catalogue and HTTP sources. Temporary page caching, queue and image decode have controlled coverage. Android package execution and authorized live reading remain open. |
| Source list, pinning and filters | Implemented but hidden | BrowseTab was outside NavStyle.tabs. MangaExploreTab now hosts mangaSourcesTab. The filter previously queried only online sources. Local is now listed even without an enabled source language. |
| Catalogue and search | Partially implemented | MainActivity retained explicit manga search intents. Explore now opens BrowseMangaSourceScreen and GlobalMangaSearchScreen. Local search uses directory names and respects source disabling. |
| Details and chapter management | Implemented but hidden | MangaScreen, MangaScreenModel, GetMangaWithChapters and SyncChaptersWithSource retain metadata, favorite, chapter refresh, read and bookmark operations. Restored via search, library and manga shortcut. Missing providers cannot refresh. |
| Library and categories | Implemented but hidden | MangaLibraryTab, MangaLibraryScreenModel, MangaLibrarySettingsDialog and CategoriesTab remain. Library and category actions are reachable. Removed obsolete More back redirect. |
| Reader and progress | Partially implemented | ReaderActivity remains in the manifest and protected by redirectIfProfileLocked. Chapter rows, history resume and updates build reader intents. ReaderViewModel saves last page, completion and separate reading history. Native drawing and lifecycle acceptance remain open. |
| History | Implemented but hidden | MangaHistoryScreenModel and mangaHistoryTab back Manga Home, including search and resume. The old HistoriesTab still redirects to Anime Library. |
| Updates | Implemented but hidden | MangaUpdatesScreenModel subscribes to real MangaUpdatesRepositoryImpl rows over a three-month window. updatesView joins favorites with chapters fetched after addition. MangaLibraryUpdateJob refreshes eligible titles. Existing exclusions can skip unread or unscheduled entries. |
| Tracking | Partially implemented | MangaTrackRepositoryImpl, TrackChapter and MangaTrackInfoDialogHomeScreen survive. External service credentials and round trips were not verified. No new tracker or sync path. |
| Database and migrations | Fully implemented and reachable | AppModule opens Database separately from AnimeDatabase. data/src/main/sqldelight contains migrations 1–32, including private tracking in 32, and data tables mangas, chapters, manga_sync, categories, mangas_categories, history, sources, extension_repos and excluded_scanlators. Library, history and update views remain. No schema change. |
| Local account ownership | Fully implemented and reachable | LocalProfileStore selects the database and preferences. MainActivity and BaseActivity guard access. M1 scopes remaining manga storage paths. |
| Unified manga account sync | Not implemented | The current account sync package has no manga projection. Tracker state, backups and SQL version columns do not establish cross-device ownership. Deferred to M7. |
| Global media context | Not implemented | NavStyle exposed only the five anime tabs. HomeScreen mapped Library to AnimeLibraryTab and Updates to ScheduleTab. M1 adds MediaMode and distinct destinations. |
| Shared UI | Fully implemented and reachable | Voyager, CinematicTabContent, adaptive rail, app bars, library grids and covers are reused. Legacy manga sections still use Material components. |
| Manga intelligence and adaptive ranking | Not implemented | Anime playback evidence cannot rank chapter providers. See [architecture](MEDIA_ARCHITECTURE.md). |

## Reader inventory

- ReadingMode maps left-to-right, right-to-left and vertical to pager viewers. WEBTOON and CONTINUOUS_VERTICAL share WebtoonViewer with different continuous flags.
- ReaderPreferences, PagerConfig and ReaderPageImageView retain navigation regions, tap/gesture zoom, scale, border crop, brightness, orientation, transitions, split/invert and rotate-to-fit for spreads. Splitting a wide image does not establish two independent pages side by side. Paired-page layout remains unverified.
- ChapterLoader selects directory, archive or EPUB loaders via LocalMangaSource.getFormat. LocalMangaSource.getPageList deliberately throws. The reader handles local documents directly. DownloadPageLoader remains for historical files. No download controls are required.
- HttpPageLoader retains queued fetch, retry and four-page preload with a 100 MiB temporary ChapterCache. It needs a registered HttpSource. ReaderActivity requests adjacent chapters. ReaderViewModel and ChapterLoader use saved instance position, last_page_read and the preserve-position preference.
- Content may be manga, manhwa or manhua. Classification depends on supplied metadata. Directions and scroll modes remain reader choices.
