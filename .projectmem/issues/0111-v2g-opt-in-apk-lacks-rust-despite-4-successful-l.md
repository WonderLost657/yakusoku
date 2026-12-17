# #0111 V2G opt-in APK lacks Rust despite 4 successful links. AGP generated source output directory differs from hardcoded script destination.

- 2026-12-17T21:12:57Z `issue`: V2G opt-in APK lacks Rust despite 4 successful links. AGP generated source output directory differs from hardcoded script destination. [app/build.gradle.kts:390]
- 2026-12-17T21:14:15Z `attempt`: Pass AGP-assigned output to android.sh at execution. Added assembly check. All four generated JNI directories now contain stripped libraries. (partial)
- 2026-12-17T21:15:12Z `fix`: AGP-assigned directories and assemble checks pass. c0bd7aabc has 22 libraries per split and 88 universal, Rust hashes match generated files, prior ARM64 libraries byte-identical.
