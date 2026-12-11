# Phase 5.1 handoff

The targeted implementation, source parity audit and automated verification are complete. Native interaction and physical-device acceptance are pending.

- [Closure report and bounded startup findings](PHASE_5_1_REPORT.md)
- [Phase 2 and Phase 3 parity inventory](PHASE_5_1_PARITY.md)
- [Physical-device steps and expected results](PHASE_5_1_CHECKLIST.md)
- [Signed ARM64 debug APK](app/build/outputs/apk/debug/app-arm64-v8a-debug.apk)
- [SHA-256 manifest](PHASE_5_1_APK.sha256)

The APK is package `xyz.jmir.tachiyomi.mi.dev`. SHA-256 is `0708ce320f482517d1fd9f675677d1eb3b72752c1ee239bd73f29e50dc85f226`. Android Debug signer SHA-256 is `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`. Run `sha256sum -c PHASE_5_1_APK.sha256` from the repo root.

Use an ARM64 physical device and a disposable profile for remaining acceptance. The original startup ANR remains open. Capture app-specific traces if the stall reproduces.
