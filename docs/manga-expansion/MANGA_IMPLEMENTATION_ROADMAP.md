# Resumable roadmap after M4

Start at [the M4 handoff](STAGE_M4_HANDOFF.md). Kotlin UI paths below are relative to app/src/main/java/eu/kanade/tachiyomi/ui. Presentation paths are under eu/kanade/presentation. Each stage needs its own acceptance evidence.

## M2 — Upstream manga extension restoration

The revised M2 scope covers Aniyomi compatibility, repository and package consent, the shared Hub and existing catalogue and reader paths. See [security](MANGA_EXTENSION_SECURITY.md), [results](STAGE_M2_REPORT.md) and [device checks](STAGE_M2_HANDOFF.md). No repository is bundled.

The broader Home, Explore, Search and Details redesign is deferred. M1 history and resume remain on Home. Keep native device and authorized-provider acceptance open. Later stages require separate authorization.

## M3 — Cinematic discovery (M3A) and immersive native reader (M3B) — Engineering complete

M3A (`e84b27c0f`) replaces history-only Manga Home with a Cinematic Noir discovery surface, Continue Reading (`GetMangaHistory` + `GetNextChapters`), refined Explore/Search (`MangaSourcesTab`, `BrowseMangaSourceScreen`, `GlobalMangaSearchScreen`), and refined `MangaScreen` details with primary CTA progression and disabled downloads. M3B (`2df9ec37e`) retains native `ReaderActivity`/`PagerViewer`/`WebtoonViewer` while delivering Cinematic Noir overlays (`ReaderAppBars`, `BottomReaderBar`), 48 dp targets, fixed `ReadingModePage` split/invert preference bindings, clamped saved positions, generation-fenced chapter switching, incognito mode-switch page retention, and `reader_error` recovery. See [M3 report](STAGE_M3_REPORT.md) and [M3 handoff](STAGE_M3_HANDOFF.md). Device checks (`M3-01`, `M3-02`, `M2-01..M2-03`, `M1-02`) remain open; M4 is not started.

## M4 — Personal reading — Engineering complete

M4 (`1376854`, verified in `278a0f6`) refines `MangaLibraryTab`, `MangaUpdatesTab`, `MangaReadingHistoryScreen`, `SettingsReaderScreen`, Continue Reading consistency, and media-aware `MoreScreen` (`You`) + `SettingsMainScreen` using Cinematic Noir Evolution v2 while preserving custom categories, display modes, `MangaLibraryUpdateJob`, incognito semantics, and anime destinations without fake analytics or downloads. See [M4 report](STAGE_M4_REPORT.md) and [M4 handoff](STAGE_M4_HANDOFF.md). Physical device checks (`M4-01`, `M4-02`, `M3-01`, `M3-02`, `M2-01..M2-03`, `M1-02`) remain open; M5 has not started.

## M5 — Integration, parity and release

Use [the matching contract](MEDIA_ARCHITECTURE.md) and the anime AdaptiveSourceSelector as a boundary reference. Implement reading-specific selection only after an authorized online source exists. Reject ambiguous editions. Verify successful-reading evidence independently from playback. Run [acceptance](MANGA_FUNCTIONAL_PRESERVATION.md) on controlled devices, compare database snapshots, rerun anime/account/YTIE regressions, and close or explicitly carry release gates. Produce a fresh signed ARM64 APK, package and certificate checks, SHA-256 and a reproducible test manifest.

## M6 — Manga Taste Intelligence Engine, separate authorization required

Review ReaderViewModel and MangaHistoryUpdate semantics alongside YtieBehaviouralEngine. Define opt-in reading sessions, inactivity, rereads, taxonomy mapping, deletion and evaluation in a separate design. No manga scoring, shared behavioral events or new collection in M1.

## M7 — Unified manga synchronization, separate authorization required

Review LocalProfileStore, LocalProfileGate, AccountSyncStore, the manga schema and tracker records. Define a media namespace, stable remote work and chapter identities, per-owner journals, tombstones, conflict handling and migration rollback. Prove isolation with offline edits, guest adoption, account switching and two-device replay. Never synchronize local paths or assume tracker IDs identify a profile.
