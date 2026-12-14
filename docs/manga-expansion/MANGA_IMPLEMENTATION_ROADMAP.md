# Resumable roadmap after M3

Start at [the M3 handoff](STAGE_M3_HANDOFF.md). Kotlin UI paths below are relative to app/src/main/java/eu/kanade/tachiyomi/ui. Presentation paths are under eu/kanade/presentation. Each stage needs its own acceptance evidence.

## M2 — Upstream manga extension restoration

The revised M2 scope covers Aniyomi compatibility, repository and package consent, the shared Hub and existing catalogue and reader paths. See [security](MANGA_EXTENSION_SECURITY.md), [results](STAGE_M2_REPORT.md) and [device checks](STAGE_M2_HANDOFF.md). No repository is bundled.

The broader Home, Explore, Search and Details redesign is deferred. M1 history and resume remain on Home. Keep native device and authorized-provider acceptance open. Later stages require separate authorization.

## M3 — Cinematic discovery (M3A) and immersive native reader (M3B) — Engineering complete

M3A (`e84b27c0f`) replaces history-only Manga Home with a Cinematic Noir discovery surface, Continue Reading (`GetMangaHistory` + `GetNextChapters`), refined Explore/Search (`MangaSourcesTab`, `BrowseMangaSourceScreen`, `GlobalMangaSearchScreen`), and refined `MangaScreen` details with primary CTA progression and disabled downloads. M3B (`2df9ec37e`) retains native `ReaderActivity`/`PagerViewer`/`WebtoonViewer` while delivering Cinematic Noir overlays (`ReaderAppBars`, `BottomReaderBar`), 48 dp targets, fixed `ReadingModePage` split/invert preference bindings, clamped saved positions, generation-fenced chapter switching, incognito mode-switch page retention, and `reader_error` recovery. See [M3 report](STAGE_M3_REPORT.md) and [M3 handoff](STAGE_M3_HANDOFF.md). Device checks (`M3-01`, `M3-02`, `M2-01..M2-03`, `M1-02`) remain open; M4 is not started.

## M4 — Personal reading

Start in library/manga/MangaLibraryTab.kt, MangaLibraryScreenModel.kt, history/manga/MangaHistoryTab.kt and updates/manga/MangaUpdatesScreenModel.kt. Reuse GetNextChapters, MangaHistoryRepositoryImpl, MangaLibraryUpdateJob and the SQL views. Add Continue Reading and refine categories, history, updates and reading preferences. Test empty shelves, duplicate chapters, read/unread changes, skipped update restrictions and profile switches during background work. Keep local records and legacy preferences recoverable.

## M5 — Integration, parity and release

Use [the matching contract](MEDIA_ARCHITECTURE.md) and the anime AdaptiveSourceSelector as a boundary reference. Implement reading-specific selection only after an authorized online source exists. Reject ambiguous editions. Verify successful-reading evidence independently from playback. Run [acceptance](MANGA_FUNCTIONAL_PRESERVATION.md) on controlled devices, compare database snapshots, rerun anime/account/YTIE regressions, and close or explicitly carry release gates. Produce a fresh signed ARM64 APK, package and certificate checks, SHA-256 and a reproducible test manifest.

## M6 — Manga Taste Intelligence Engine, separate authorization required

Review ReaderViewModel and MangaHistoryUpdate semantics alongside YtieBehaviouralEngine. Define opt-in reading sessions, inactivity, rereads, taxonomy mapping, deletion and evaluation in a separate design. No manga scoring, shared behavioral events or new collection in M1.

## M7 — Unified manga synchronization, separate authorization required

Review LocalProfileStore, LocalProfileGate, AccountSyncStore, the manga schema and tracker records. Define a media namespace, stable remote work and chapter identities, per-owner journals, tombstones, conflict handling and migration rollback. Prove isolation with offline edits, guest adoption, account switching and two-device replay. Never synchronize local paths or assume tracker IDs identify a profile.
