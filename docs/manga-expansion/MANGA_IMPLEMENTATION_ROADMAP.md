# Resumable roadmap after M2

Start at [the handoff](STAGE_M2_HANDOFF.md). Kotlin UI paths below are relative to app/src/main/java/eu/kanade/tachiyomi/ui. Presentation paths are under eu/kanade/presentation. Each stage needs its own acceptance evidence.

## M2 — Upstream manga extension restoration

The revised M2 scope covers Aniyomi compatibility, repository and package consent, the shared Hub and existing catalogue and reader paths. See [security](MANGA_EXTENSION_SECURITY.md), [results](STAGE_M2_REPORT.md) and [device checks](STAGE_M2_HANDOFF.md). No repository is bundled.

The broader Home, Explore, Search and Details redesign is deferred. M1 history and resume remain on Home. Keep native device and authorized-provider acceptance open. Later stages require separate authorization.

## M3 — Immersive reader

Use reader/ReaderActivity.kt, ReaderViewModel.kt, setting/ReadingMode.kt, setting/ReaderPreferences.kt, loader/ChapterLoader.kt, loader/HttpPageLoader.kt, viewer/pager and viewer/webtoon. Keep the native engine. Verify orientation, chapter transitions, accessibility, gestures, spread handling, zoom and rendering with real images. Reopen mid-chapter after rotation, background and process death. Validate corrupt archives and bounded online preloading when an approved provider exists. Never substitute compilation for native evidence.

## M4 — Personal reading

Start in library/manga/MangaLibraryTab.kt, MangaLibraryScreenModel.kt, history/manga/MangaHistoryTab.kt and updates/manga/MangaUpdatesScreenModel.kt. Reuse GetNextChapters, MangaHistoryRepositoryImpl, MangaLibraryUpdateJob and the SQL views. Add Continue Reading and refine categories, history, updates and reading preferences. Test empty shelves, duplicate chapters, read/unread changes, skipped update restrictions and profile switches during background work. Keep local records and legacy preferences recoverable.

## M5 — Integration, parity and release

Use [the matching contract](MEDIA_ARCHITECTURE.md) and the anime AdaptiveSourceSelector as a boundary reference. Implement reading-specific selection only after an authorized online source exists. Reject ambiguous editions. Verify successful-reading evidence independently from playback. Run [acceptance](MANGA_FUNCTIONAL_PRESERVATION.md) on controlled devices, compare database snapshots, rerun anime/account/YTIE regressions, and close or explicitly carry release gates. Produce a fresh signed ARM64 APK, package and certificate checks, SHA-256 and a reproducible test manifest.

## M6 — Manga Taste Intelligence Engine, separate authorization required

Review ReaderViewModel and MangaHistoryUpdate semantics alongside YtieBehaviouralEngine. Define opt-in reading sessions, inactivity, rereads, taxonomy mapping, deletion and evaluation in a separate design. No manga scoring, shared behavioral events or new collection in M1.

## M7 — Unified manga synchronization, separate authorization required

Review LocalProfileStore, LocalProfileGate, AccountSyncStore, the manga schema and tracker records. Define a media namespace, stable remote work and chapter identities, per-owner journals, tombstones, conflict handling and migration rollback. Prove isolation with offline edits, guest adoption, account switching and two-device replay. Never synchronize local paths or assume tracker IDs identify a profile.
