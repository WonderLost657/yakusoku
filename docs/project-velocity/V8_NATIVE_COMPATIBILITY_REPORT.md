# V8F native compatibility

Use the [88-entry pin, licensing and linkage matrix](NATIVE_LIBRARY_ALIGNMENT_MATRIX.md) with the [replacement investigation](ANDROID_16K_COMPATIBILITY_REPORT.md). No dependency, ABI, export, loader or Rust activation change. #0112 remains a distribution blocker. The six ARM64 names below have 4096-byte minimum LOAD alignment.

* archive-jni requires a libarchive upgrade from 1.1.4 to a verified page-compatible build, with encrypted archive and API 26 tests.
* ffmpegkit and ffmpegkit_abidetect require matching jmir1 1.18 codec flags, ABI detection, JNI exports and shared FFmpeg dependency closure with MPV. Recheck license obligations.
* imagedecoder needs a reproducible equivalent of the archived codec build. quickjs needs script and exception parity with Cash 0.9.2. sqlite3x needs a compatible Requery engine, strict parity, rollback and concurrent reopen evidence.

No validated equivalent set available. NDK 27 max-page-size=16384 applies only at link time. Rebuild and verify every affected ABI, notices, minimum SDK, symbols and DT_NEEDED before substitution. Require both page sizes on device including actual decode and [JNI](ANDROID_JNI_ACCEPTANCE_REPORT.md). ZIP alignment alone cannot qualify these binaries. See [candidate comparison](STAGE_V8_REPORT.md).
