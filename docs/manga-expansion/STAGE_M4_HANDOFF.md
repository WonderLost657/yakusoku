# Stage M4 handoff

Start with [the M4 report](STAGE_M4_REPORT.md), [M3 handoff](STAGE_M3_HANDOFF.md), [capability audit](MANGA_CAPABILITY_AUDIT.md), and [media architecture](MEDIA_ARCHITECTURE.md). Stage M4 stopped after personal reading refinement and automated verification; **Stage M5, MTIE, and manga synchronization have not started**. No remote push, schema migration, download UI, reading telemetry, or production deploy was added.

## Commits & reproducible verification

1. **Checkpoints:** Stage M4 implementation (`1376854`) and Stage M4 verification suite (`278a0f6`), layered locally on top of Stage M3 docs baseline `96bbb6267`.
2. **Inspect staged APK:** `app/build/outputs/manga-m4/yakusoku-m4-arm64-v8a-debug.apk` (`xyz.jmir.tachiyomi.mi.dev`, `versionCode=132`, `versionName=0.18.2.1-8392`, `arm64-v8a`, `100,100,979` bytes, SHA-256 `fd37f7d08daaf74f3d546b06babf51d86ccdf6abea5be6bf5e3dd003d17a804f`, `CN=Android Debug` cert SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`).
3. **Note on test isolation:** Run `*AnimeDetailsMetadataAndSourceTest*` in a separate Gradle invocation from `*MangaDiscoveryStageM3Test*` unless `AnimeDetailsMetadataAndSourceTest` isolates its relaxed `SourcePreferences` `Injekt` binding, so `@Config(sdk = [28])` Robolectric runs do not share relaxed mock state across suites.

## Physical device acceptance checklist (`M4-01`, `M4-02`, plus `M1-02`, `M2-01..M2-03`, `M3-01`, `M3-02`)

Run on a physical ARM64 Android device using disposable test profiles:

1. **M4 Library, Categories & Continue Reading (`M4-01`):** Seed custom categories and mixed-status titles; verify all 4 display modes, category tab switching, filter/sort chips, search, unreliable total suppression (`Caught up` vs `Completed`, no fake `%`), long-press selection without accidental `ReaderActivity` launch, bulk mark read/unread, bookmark preservation, Continue Reading consistency across Home/Details/Library/History, and zero download actions.
2. **M4 Updates, History, Reader Preferences & Shared `You` (`M4-02`):** Verify `MangaUpdatesTab` date headers (`Discovered` vs `Published`), `ALL`/`UNREAD`/`BOOKMARKED` chips, grouped manga vs chapter click targets, manual refresh and category exclusions, `MangaReadingHistoryScreen` search/identity/`Page N`/delete confirmation copy without fake session analytics, `SettingsReaderScreen` global defaults vs per-series overrides (including split/invert bindings), `MoreScreen` media-aware stats + preserved `ANIME` access, compact/expanded widths, large font scaling, and TalkBack traversal.
3. **Regression & profile isolation:** Confirm incognito mode suppresses history, revoked/uninstalled sources keep library records intact, and switching profiles isolates manga libraries, updates, and notifications from anime data.

Next stage (requires separate authorization): [M5 — Integration, parity and release](MANGA_IMPLEMENTATION_ROADMAP.md#m5--integration-parity-and-release).
