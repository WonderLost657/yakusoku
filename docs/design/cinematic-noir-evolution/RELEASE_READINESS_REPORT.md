# Stage H release readiness

**Hold production.** The ARM64 debug candidate is available for controlled device testing. It is not signed for production distribution. No deployment, remote Git change or live account test took place.

## Verified artifact

- [Local APK](../../../app/build/outputs/stage-h/Yakusoku-1cb72b0f9-arm64-v8a-debug.apk) and [checksum](../../../app/build/outputs/stage-h/SHA256SUMS). Generated outputs stay local and are excluded from Git. Copy them before a clean build.
- Source commit `1cb72b0f96570097d7bb4073ab72e6b269943ea9`. BuildConfig reports `1cb72b0f9`. Later documentation and memory commits do not change the APK.
- Package `xyz.jmir.tachiyomi.mi.dev`, version `0.18.2.1-8371`, code 132. Debuggable, minimum API 26, target 36. Only arm64-v8a native libraries, including libmpv.so.
- 99,756,763 bytes. SHA-256 `4cdb2c3417aa765612da6f91bd2baed060a02a37562ec3a93b7011c98c48e0da`.
- Android Debug certificate SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`. APK signature v2 verified.
- Moved the prior ARM64 output aside before Gradle packaging. Verified new file timestamp against build start, aapt dump badging, ZIP integrity, native entries, apksigner verify --verbose --print-certs and sha256sum. The saved copy passed sha256sum -c. The combined Gradle command exited 1 for a performance test. With --continue, packageDebug and assembleDebug completed. D8 8.9.32 emitted Kotlin metadata rewrite warnings. Runtime impact is unknown. Require device smoke tests and toolchain review before distribution.

## Status matrix

| Gate | Status |
|---|---|
| Feature implementation | Complete within prior scope. |
| Design implementation | A–G complete. No new redesign. |
| Source verification | Targeted review complete. Runtime effects still require acceptance. |
| Automated verification | Comprehensive run complete with exceptions. Two app failures repaired and verified. Catalog timing failed under Gradle and passed once in isolation. Two opt-in account tests skipped. See [ledger](REGRESSION_RESULTS.md). |
| Migration integrity | Verified on synthetic 139–147 upgrades and clean schema, including generated driver checks. Installed data upgrades pending. |
| Native visual acceptance | Pending. No current visual score. |
| Actual MPV | Pending. Bundled library and state tests cannot establish media playback. |
| Physical devices | Pending, including upgrades, accessibility, offline and adaptive layouts. |
| Startup ANR | Unresolved #0052/#0056. |
| Intermittent recovery | #0061 test ordering resolved. Five application and five playback repeats passed. Separate checkpoint race repaired. |
| Security and performance | Targeted fixes verified except unresolved catalog timing #0083. D8 warning #0084 remains open. |
| Production deployment | Pending separate authorization. |
| Two-device sync | Pending #0027, including on-device YTIE reconstruction. |
| Release blockers | Open automated timing gate, startup diagnosis, native acceptance, upgrades, runtime privacy and hosted verification. |
| Deferred | #0032 provenance, learned ranking and unrelated enhancement work. |

Use [the checklist](RELEASE_CHECKLIST.md) to resume. Do not infer unconditional engineering or production acceptance from a signed artifact.
