# Stage M2 handoff

Start with [the M2 report](STAGE_M2_REPORT.md), [extension security](MANGA_EXTENSION_SECURITY.md), [capability audit](MANGA_CAPABILITY_AUDIT.md), and [media architecture](MEDIA_ARCHITECTURE.md). Upstream reference: [Aniyomi `97414446b8a95994c72dd33c41c971a89d4d25b8`](https://github.com/aniyomiorg/aniyomi/tree/97414446b8a95994c72dd33c41c971a89d4d25b8).

No push, service deployment, schema migration, MTIE, manga sync, or live third-party repository bundling was performed.

## Reproduce automated verification and fixture build

1. Use JDK 17 and Android SDK (`build-tools/35.0.1`, `platforms/android-36`). Run the Gradle command in [the M2 report](STAGE_M2_REPORT.md) to verify all 471 unit/Robolectric tests and build `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk`.
2. Regenerate the controlled extension fixture APK (`org.yakusoku.fixture.manga`, `Catalogue` local interceptor) with `scripts/build-manga-fixture.sh` after `:app:compileDebugUnitTestKotlin` if needed. Output lands in `app/build/outputs/manga-m2/fixture/`. Never ship test classes in the app APK.
3. Verify the app APK signature and SHA-256 (`b2398db59d687a1e6113c2d5faddd374e03bec37e015f62eb55c2a2d07681d73`) with `apksigner` and `aapt`.

## Hardware acceptance checklist (`M2-01` .. `M2-03`)

Run on a reliable physical ARM64 Android device with disposable profiles (never personal libraries):

1. **Controlled repository & installation (`M2-01`):** Serve `app/build/outputs/manga-m2/fixture/` over local HTTPS with a device-trusted certificate. In Manga Explore -> Extension Hub -> Manga -> Repositories, enter the `index.min.json` URL, verify the SHA-256 fingerprint (`62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`), and approve. Install `fixture-1.apk` via Android installer confirmation (including `REQUEST_INSTALL_PACKAGES` grant and cancellation path).
2. **Explicit trust & native DEX loading (`M2-01`):** Confirm `org.yakusoku.fixture.manga` appears as untrusted in Installed until explicitly trusted via the security dialog, then loads via `ChildFirstPathClassLoader`.
3. **Catalogue, search, Details & online reader (`M2-01`):** Open Manga Explore -> Controlled catalogue, test Popular/Latest/Filter, Global Manga Search, Manga Details, favorite, chapter listing, `ReaderActivity` launch (`HttpPageLoader` + `ChapterCache`), page decode, and reading progress persistence across restart.
4. **Update, disable, revoke & uninstall (`M2-01`, `M2-03`):** Publish `index-2.json` (`fixture-2.apk`), verify Updates count and APK update, confirm changed `versionCode` requires fresh trust, toggle source/extension off (`StubMangaSource` fallback preserves library/chapters/history), revoke trust + restart process, and uninstall via Android confirmation.
5. **Isolation & regressions (`M1-02`, `M2-02`):** Switch profiles and verify repository approvals, package trust, disabled sources, `ChapterCache`, and `manga_source_<id>` preferences stay isolated. Verify Anime Extension Hub, MPV playback, Patch 01 Firebase cold-start/sign-in, Adaptive Source Selection, and YTIE totals remain unaffected. Before testing any live third-party provider, separately review origin, signer, rights, age restrictions, and dependencies (`M2-02`).

Next stage: [M3 — Immersive reader](MANGA_IMPLEMENTATION_ROADMAP.md#m3--immersive-reader) once authorized. Stop at M2.
