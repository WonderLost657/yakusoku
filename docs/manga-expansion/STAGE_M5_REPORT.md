# Stage M5 Report

Stage M5 completes the planned manga expansion through adaptive manga source selection, unified YTIE integration verification, data/security hardening, test isolation, and release-candidate packaging.

## Review Index

- Architecture & Source Selection: [MANGA_ADAPTIVE_SOURCE_SELECTION.md](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/docs/manga-expansion/MANGA_ADAPTIVE_SOURCE_SELECTION.md), [MEDIA_ARCHITECTURE.md](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/docs/manga-expansion/MEDIA_ARCHITECTURE.md)
- Integration & Verification: [FINAL_INTEGRATION_REPORT.md](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/docs/manga-expansion/FINAL_INTEGRATION_REPORT.md)
- Open Issues & Risk Register: [RELEASE_ISSUES.md](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/docs/design/cinematic-noir-evolution/RELEASE_ISSUES.md)
- Release Status & Checklist: [RELEASE_READINESS_REPORT.md](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/docs/design/cinematic-noir-evolution/RELEASE_READINESS_REPORT.md), [RELEASE_CHECKLIST.md](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/docs/design/cinematic-noir-evolution/RELEASE_CHECKLIST.md)
- Physical-Device Acceptance: [PHYSICAL_DEVICE_ACCEPTANCE.md](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/docs/design/cinematic-noir-evolution/PHYSICAL_DEVICE_ACCEPTANCE.md)

## Known Limitations & Unverified Hardware Gates

- **Manga extension trust & DEX loading**: In-process third-party DEX extensions remain Android-process code without a kernel/process sandbox (`MANGA_EXTENSION_SECURITY.md`). Package trust requires per-build `(pkgName, versionCode, signerSha256, installedAt)` confirmation; physical-device DEX execution stays pending (`M2`).
- **Ambiguous work & chapter equivalence**: Adaptive manga source selection rejects title-only or substring matches and leaves cross-source chapter progress independent rather than guessing numeric chapter mapping.
- **Cold N=500 GC variance (`#0083`)**: Full-suite `-Xmx512m` execution triggered one `1186.542 ms` cold pause at `N=500` while warm median (`109.974 ms`) and isolated `N=500` (`43.412 ms` cold, `55.883 ms` warm median) passed cleanly.
- **Hardware, native & production gates**: `adb devices -l` reported zero connected devices or emulators; startup ANRs (`#0052/#0056`), Patch 01 account recovery on device, native ReaderActivity rendering, actual MPV playback, real-world recommendation quality, production backend deployment (`#0027`), deferred feedback provenance (`#0032`), and deferred manga cloud sync remain pending outside host unit verification.
