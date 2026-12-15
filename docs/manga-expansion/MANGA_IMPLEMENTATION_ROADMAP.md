# Resumable roadmap after M4.5

Start at [the unified intelligence handoff](STAGE_M4_5_HANDOFF.md). Kotlin UI paths below are relative to app/src/main/java/eu/kanade/tachiyomi/ui. Presentation paths are under eu/kanade/presentation. Each stage needs its own acceptance evidence.

## M2 — Upstream manga extension restoration

The revised M2 scope covers Aniyomi compatibility, repository and package consent, the shared Hub and existing catalogue and reader paths. See [security](MANGA_EXTENSION_SECURITY.md), [results](STAGE_M2_REPORT.md) and [device checks](STAGE_M2_HANDOFF.md). No repository is bundled.

The broader Home, Explore, Search and Details redesign is deferred. M1 history and resume remain on Home. Keep native device and authorized-provider acceptance open. Later stages require separate authorization.

## M3 — Cinematic discovery (M3A) and immersive native reader (M3B) — Engineering complete

M3A (`e84b27c0f`) replaces history-only Manga Home with a Cinematic Noir discovery surface, Continue Reading (`GetMangaHistory` + `GetNextChapters`), refined Explore/Search (`MangaSourcesTab`, `BrowseMangaSourceScreen`, `GlobalMangaSearchScreen`), and refined `MangaScreen` details with primary CTA progression and disabled downloads. M3B (`2df9ec37e`) retains native `ReaderActivity`/`PagerViewer`/`WebtoonViewer` while delivering Cinematic Noir overlays (`ReaderAppBars`, `BottomReaderBar`), 48 dp targets, fixed `ReadingModePage` split/invert preference bindings, clamped saved positions, generation-fenced chapter switching, incognito mode-switch page retention, and `reader_error` recovery. See [M3 report](STAGE_M3_REPORT.md) and [M3 handoff](STAGE_M3_HANDOFF.md). Device checks (`M3-01`, `M3-02`, `M2-01..M2-03`, `M1-02`) remain open; M4 is not started.

## M4 — Personal reading — Engineering complete

M4 (`1376854`, verified in `278a0f6`) refines `MangaLibraryTab`, `MangaUpdatesTab`, `MangaReadingHistoryScreen`, `SettingsReaderScreen`, Continue Reading consistency, and media-aware `MoreScreen` (`You`) + `SettingsMainScreen` using Cinematic Noir Evolution v2 while preserving custom categories, display modes, `MangaLibraryUpdateJob`, incognito semantics, and anime destinations without fake analytics or downloads. See [M4 report](STAGE_M4_REPORT.md) and [M4 handoff](STAGE_M4_HANDOFF.md). Physical device checks (`M4-01`, `M4-02`, `M3-01`, `M3-02`, `M2-01..M2-03`, `M1-02`) remain open; M5 has not started.

## M4.5 — Unified Taste Intelligence

Reading observations, scoped preferences and statistical discovery extend YTIE locally; no second engine was built. Transfer and recording default off. See [verification](STAGE_M4_5_REPORT.md) and [handoff](STAGE_M4_5_HANDOFF.md). Close the remaining device gates (`M4.5-01..M4.5-05`) before starting M5.

## M5 — Integration, parity and release — Engineering complete (host verified; device gates retained)

Implemented Adaptive Manga Source Selection (`1623ff5a4`), verified unified intelligence integration (`0bb3c6537`), hardened DB schema `139 -> 148` & `24 -> 33` upgrades + notification profile isolation + outbound sync boundaries (`05b795513`), isolated Injekt/dispatcher test leaks & documented `#0083`/`#0084` (`8b7840e91`, `54e47830e`), polished `MangaSourcePicker` (`f6a45b17d`), and packaged a fresh signed ARM64 debug APK (`yakusoku-0.18.2.1-8406-m5-arm64-v8a-debug.apk`). See [STAGE_M5_REPORT.md](STAGE_M5_REPORT.md), [FINAL_INTEGRATION_REPORT.md](FINAL_INTEGRATION_REPORT.md), and [STAGE_M5_HANDOFF.md](STAGE_M5_HANDOFF.md). Hardware/physical-device acceptance (`M1`–`M5`, `Patch 01`, `#0052/#0056`) and production deploy (`#0027`, `#0032`) remain gated.


## M7 — Unified manga synchronization, separate authorization required

Review LocalProfileStore, LocalProfileGate, AccountSyncStore, the manga schema and tracker records. Define a media namespace, stable remote work and chapter identities, per-owner journals, tombstones, conflict handling and migration rollback. Prove isolation with offline edits, guest adoption, account switching and two-device replay. Never synchronize local paths or assume tracker IDs identify a profile.
