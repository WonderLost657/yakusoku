# V7G page sizes

Follow [Android page size guidance](https://developer.android.com/guide/practices/page-sizes). AGP 8.5.1+ supports appropriate uncompressed packaging. NDK r28+ defaults to flexible alignment. Existing NDK 27.1.12297006 uses API 26 clang with explicit max-page-size=16384 for Rust. That flag cannot repair prebuilt AARs. Check ELF program headers independently of ZIP offsets. See [inventory](NATIVE_LIBRARY_ALIGNMENT_MATRIX.md).

#0112 stays open. No drop-in replacement accepted.

* [libarchive 1.1.5](https://github.com/zhanghai/libarchive-android/releases/tag/v1.1.5) adds page support and changes the underlying archive release. Only 1.1.4 cached. Verify encrypted and multi-format archive decoding and minimum API on both page sizes before adoption.
* [SQLite Android](https://github.com/requery/sqlite-android) has newer builds. Only 3.45.0 cached. Require verified ELF, extension API, strict upgrades, transaction and concurrency tests before changing the engine.
* [Image decoder](https://github.com/tachiyomiorg/image-decoder) is archived. Require a reproducible codec-equivalent build and reader tests. No confirmed compatible pin for [Cash QuickJS](https://github.com/cashapp/quickjs-java). Verify extension scripts and exception behavior.
* Both wrappers belong to [jmir1 FFmpeg Kit](https://github.com/jmir1/ffmpeg-kit). Require matching JNI exports, codec flags, C++ runtime and MPV dependency closure. No validated equivalent fork. Never edit ELF headers to disguise alignment.

For already aligned artifacts retain current pins. Check page size with adb shell getconf PAGE_SIZE, record any compatibility mode, then install and exercise the [JNI and media matrix](ANDROID_JNI_ACCEPTANCE_REPORT.md) on 4096 and 16384 byte ARM64 systems. Neither runtime verified. Do not approve 16 KiB distribution.

All four debug splits contain 22 libraries each. All 88 native entry offsets are multiples of 16384. Both 64-bit splits have six minimum PT_LOAD values of 4096 bytes (archive-jni, ffmpegkit, ffmpegkit_abidetect, imagedecoder, quickjs, sqlite3x). Both 32-bit splits additionally have c++_shared below 16384. The 32-bit figures are inventory, not a claim that those ABIs require a 16 KiB kernel. Rust has 16384 on every ABI.
