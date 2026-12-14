# Stage M3 handoff

Start with [the M3 report](STAGE_M3_REPORT.md), [M2 handoff](STAGE_M2_HANDOFF.md), [capability audit](MANGA_CAPABILITY_AUDIT.md), and [media architecture](MEDIA_ARCHITECTURE.md). Stage M3 stopped after M3A + M3B engineering verification; **Stage M4 has not started**. No remote push, backend deployment, schema migration, download UI, MTIE, or manga sync was added.

## Commits & reproducible verification

1. **Checkpoints:** M3A discovery (`e84b27c0f`), M3B native reader (`2df9ec37e`), and Stage M3 verification suite (`68ffb24a1`), branched locally on top of M2 baseline `41d515bd2`.
2. **Re-run Stage M3 + regression suites & build APK:** Run the Gradle command in [the M3 report](STAGE_M3_REPORT.md) with JDK 17 and Android SDK (`build-tools/35.0.1`, `platforms/android-36`).
3. **Inspect staged APK:** `app/build/outputs/manga-m3/yakusoku-m3-arm64-v8a-debug.apk` (`xyz.jmir.tachiyomi.mi.dev`, `versionCode=132`, `versionName=0.18.2.1-8389`, `arm64-v8a`, SHA-256 `317a504fc57504242d3f82473a2175a5493db44fa5599ae18ba77ae5fda49818`, `CN=Android Debug` cert SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`).

## Physical device acceptance checklist (`M3-01`, `M3-02`, plus `M1-02` & `M2-01..M2-03`)

Run on a reliable physical ARM64 Android device using disposable test profiles:

1. **M3A discovery & metadata (`M3-01`):** Switch MediaMode to Manga on a clean profile with no online sources enabled; verify Manga Home renders Hero, Quick Access, `LocalMangaSource`, Library links, and `MangaNoOnlineSourceBanner` without network errors. Install & trust the M2 controlled fixture APK (`M2-01`) and verify Popular, Latest, Continue Reading (`MangaScreen` vs `Resume reading`), `GlobalMangaSearchScreen` query/scroll restoration back from Details, `BrowseMangaSourceScreen` filters/pagination retry, and `MangaScreen` CTA transitions (`Start reading` -> `Continue reading` -> `Read next chapter` -> `All N chapters read`).
2. **M3B native reader & recovery (`M3-02`):** Open local archive/directory and controlled HTTP chapters in `ReaderActivity`. Verify overlay show/hide animation (`reduced_motion` off and on), 48 dp touch targets, top/bottom bar Settings launch, `"1 / 1"` single-page indicator, all five `ReadingMode` selections, fixed `ReadingModePage` split/invert switches, rapid prev/next chapter switching, incognito mode-switch page retention without DB writes, configuration rotation/background/process-death restore, and `reader_error` overlay recovery actions (`Retry`, `Switch mode`, `Back`) on network off / missing file / corrupt archive.
3. **TalkBack, insets & regression checks (`M1-02`, `M2-02`):** Verify TalkBack focus order across Manga Home, Explore, Search, Details, and `ReaderAppBars`/`BottomReaderBar` (including hidden-overlay non-interception); confirm Anime Home, Discovery, Search, MPV playback, Patch 01 Firebase auth recovery, Adaptive Source Selection, and YTIE tables remain untouched by manga reading.

Next stage (requires separate authorization): [M4 — Personal reading](MANGA_IMPLEMENTATION_ROADMAP.md#m4--personal-reading).
