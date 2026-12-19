# Native inventory for 9ef34687c

All 88 split libraries matched the universal APK byte for byte. All 84 third-party entries matched cached AAR bytes directly or after NDK 27.1.12297006 llvm-strip --strip-unneeded. The other four are local Rust builds. Coordinates identify distribution artifacts. Preserve bundled notices and review underlying sources before redistribution. These are review flags, not a complete legal clearance. See [replacement status](ANDROID_16K_COMPATIBILITY_REPORT.md).

|Libraries (lib prefix and .so omitted)|Origin and pin|License review|
|---|---|---|
|androidx.graphics.path|Google Maven androidx.graphics:graphics-path 1.0.1|Apache 2.0 notices|
|archive-jni|Maven me.zhanghai.android.libarchive:library 1.1.4|Apache 2.0 wrapper, preserve libarchive and codec notices|
|avcodec, avdevice, avfilter, avformat, avutil, swresample, swscale, ffmpegkit, ffmpegkit_abidetect, c++_shared|JitPack com.github.jmir1:ffmpeg-kit 1.18|Check configured LGPL/GPL codecs, corresponding source and relinking obligations. Preserve LLVM runtime notices|
|mpv, player, postproc, xml2|JitPack com.github.aniyomiorg:aniyomi-mpv-lib 1.18.n|MIT wrapper, check MPV and postproc GPL/LGPL build flags and source obligations, libxml2 notices|
|conscrypt_jni|Maven org.conscrypt:conscrypt-android 2.5.3|Apache 2.0 and bundled crypto notices|
|imagedecoder|JitPack com.github.tachiyomiorg:image-decoder 41c059e540|MPL 2.0 covered source and codec notices|
|quickjs|Maven app.cash.quickjs:quickjs-android 0.9.2|Apache 2.0 wrapper and QuickJS MIT notice|
|sqlite3x|JitPack com.github.requery:sqlite-android 3.45.0|Apache 2.0 wrapper and SQLite provenance|
|yakusoku_core|local native/Cargo.lock at 9ef34687c|Retain project and Rust dependency licensing|
|zstd-kmp|Maven com.squareup.zstd:zstd-kmp-android 0.4.0|Check wrapper and embedded Zstandard notices|

Regenerate from repository root with `python3 docs/project-velocity/native_inventory.py app/build/outputs/apk/debug/app-{arm64-v8a,armeabi-v7a,x86,x86_64}-debug.apk`. System dependencies are shown alongside packaged libraries. Zero in the ZIP column means aligned. Minimum PT_LOAD below 16384 is flagged separately from ZIP and runtime support.

|ABI|Library|Minimum LOAD bytes|ZIP offset mod 16384|DT_NEEDED|
|---|---|---:|---:|---|
|arm64-v8a|libandroidx.graphics.path.so|16384|0|libm.so, libdl.so, libc.so|
|arm64-v8a|libarchive-jni.so|4096|0|liblog.so, libm.so, libdl.so, libc.so|
|arm64-v8a|libavcodec.so|16384|0|libswresample.so, libavutil.so, libm.so, libandroid.so, libmediandk.so, libz.so, libdl.so, libc.so|
|arm64-v8a|libavdevice.so|16384|0|libavformat.so, libavutil.so, libc.so|
|arm64-v8a|libavfilter.so|16384|0|libswscale.so, libpostproc.so, libavformat.so, libavcodec.so, libswresample.so, libavutil.so, libm.so, libc.so|
|arm64-v8a|libavformat.so|16384|0|libavcodec.so, libavutil.so, libm.so, libxml2.so, libz.so, libc.so|
|arm64-v8a|libavutil.so|16384|0|libm.so, libandroid.so, libdl.so, libc.so|
|arm64-v8a|libc++_shared.so|16384|0|libc.so, libm.so, libdl.so|
|arm64-v8a|libconscrypt_jni.so|16384|0|liblog.so, libm.so, libdl.so, libc.so|
|arm64-v8a|libffmpegkit.so|4096|0|libavfilter.so, libavformat.so, libavcodec.so, libavutil.so, libswresample.so, libavdevice.so, libswscale.so, liblog.so, libz.so, libandroid.so, libc.so, libm.so, libdl.so|
|arm64-v8a|libffmpegkit_abidetect.so|4096|0|liblog.so, libz.so, libandroid.so, libc.so, libm.so, libdl.so|
|arm64-v8a|libimagedecoder.so|4096|0|libz.so, libandroid.so, libjnigraphics.so, liblog.so, libm.so, libdl.so, libc.so|
|arm64-v8a|libmpv.so|16384|0|libm.so, libz.so, libavcodec.so, libavfilter.so, libavformat.so, libavutil.so, libdl.so, libc++_shared.so, libswresample.so, libswscale.so, libandroid.so, libavdevice.so, libOpenSLES.so, libEGL.so, libc.so|
|arm64-v8a|libplayer.so|16384|0|libswscale.so, libavcodec.so, libmpv.so, liblog.so, libGLESv3.so, libEGL.so, libc.so, libm.so, libc++_shared.so, libdl.so|
|arm64-v8a|libpostproc.so|16384|0|libavutil.so, libc.so|
|arm64-v8a|libquickjs.so|4096|0|libm.so, libdl.so, libc.so|
|arm64-v8a|libsqlite3x.so|4096|0|libdl.so, liblog.so, libc.so, libm.so|
|arm64-v8a|libswresample.so|16384|0|libavutil.so, libm.so, libc.so|
|arm64-v8a|libswscale.so|16384|0|libavutil.so, libm.so, libc.so|
|arm64-v8a|libxml2.so|16384|0|libm.so, libdl.so, libc.so|
|arm64-v8a|libyakusoku_core.so|16384|0|libdl.so, libc.so|
|arm64-v8a|libzstd-kmp.so|16384|0|libm.so, libdl.so, libc.so|
|armeabi-v7a|libandroidx.graphics.path.so|16384|0|libm.so, libdl.so, libc.so|
|armeabi-v7a|libarchive-jni.so|4096|0|liblog.so, libm.so, libdl.so, libc.so|
|armeabi-v7a|libavcodec.so|16384|0|libswresample.so, libavutil.so, libm.so, libandroid.so, libmediandk.so, libz.so, libdl.so, libc.so|
|armeabi-v7a|libavdevice.so|16384|0|libavformat.so, libavutil.so, libc.so|
|armeabi-v7a|libavfilter.so|16384|0|libswscale.so, libpostproc.so, libavformat.so, libavcodec.so, libswresample.so, libavutil.so, libm.so, libc.so|
|armeabi-v7a|libavformat.so|16384|0|libavcodec.so, libavutil.so, libm.so, libxml2.so, libz.so, libc.so|
|armeabi-v7a|libavutil.so|16384|0|libm.so, libandroid.so, libdl.so, libc.so|
|armeabi-v7a|libc++_shared.so|4096|0|libc.so, libm.so, libdl.so|
|armeabi-v7a|libconscrypt_jni.so|16384|0|liblog.so, libm.so, libdl.so, libc.so|
|armeabi-v7a|libffmpegkit.so|4096|0|libavfilter.so, libavformat.so, libavcodec.so, libavutil.so, libswresample.so, libavdevice.so, libswscale.so, liblog.so, libz.so, libandroid.so, libc.so, libm.so, libdl.so|
|armeabi-v7a|libffmpegkit_abidetect.so|4096|0|liblog.so, libz.so, libandroid.so, libc.so, libm.so, libdl.so|
|armeabi-v7a|libimagedecoder.so|4096|0|libz.so, libandroid.so, libjnigraphics.so, liblog.so, libm.so, libdl.so, libc.so|
|armeabi-v7a|libmpv.so|16384|0|libm.so, libz.so, libavcodec.so, libavfilter.so, libavformat.so, libavutil.so, libdl.so, libc++_shared.so, libswresample.so, libswscale.so, libandroid.so, libavdevice.so, libOpenSLES.so, libEGL.so, libc.so|
|armeabi-v7a|libplayer.so|16384|0|libswscale.so, libavcodec.so, libmpv.so, liblog.so, libGLESv3.so, libEGL.so, libc.so, libm.so, libc++_shared.so, libdl.so|
|armeabi-v7a|libpostproc.so|16384|0|libavutil.so, libc.so|
|armeabi-v7a|libquickjs.so|4096|0|libm.so, libdl.so, libc.so|
|armeabi-v7a|libsqlite3x.so|4096|0|libdl.so, liblog.so, libc.so, libm.so|
|armeabi-v7a|libswresample.so|16384|0|libavutil.so, libm.so, libc.so|
|armeabi-v7a|libswscale.so|16384|0|libavutil.so, libm.so, libc.so|
|armeabi-v7a|libxml2.so|16384|0|libm.so, libdl.so, libc.so|
|armeabi-v7a|libyakusoku_core.so|16384|0|libdl.so, libc.so|
|armeabi-v7a|libzstd-kmp.so|16384|0|libm.so, libdl.so, libc.so|
|x86|libandroidx.graphics.path.so|16384|0|libm.so, libdl.so, libc.so|
|x86|libarchive-jni.so|4096|0|liblog.so, libm.so, libdl.so, libc.so|
|x86|libavcodec.so|16384|0|libswresample.so, libavutil.so, libm.so, libandroid.so, libmediandk.so, libz.so, libdl.so, libc.so|
|x86|libavdevice.so|16384|0|libavformat.so, libavutil.so, libc.so|
|x86|libavfilter.so|16384|0|libswscale.so, libpostproc.so, libavformat.so, libavcodec.so, libswresample.so, libavutil.so, libm.so, libc.so|
|x86|libavformat.so|16384|0|libavcodec.so, libavutil.so, libm.so, libxml2.so, libz.so, libc.so|
|x86|libavutil.so|16384|0|libm.so, libandroid.so, libdl.so, libc.so|
|x86|libc++_shared.so|4096|0|libc.so, libm.so, libdl.so|
|x86|libconscrypt_jni.so|16384|0|liblog.so, libm.so, libdl.so, libc.so|
|x86|libffmpegkit.so|4096|0|libavfilter.so, libavformat.so, libavcodec.so, libavutil.so, libswresample.so, libavdevice.so, libswscale.so, liblog.so, libz.so, libandroid.so, libc.so, libm.so, libdl.so|
|x86|libffmpegkit_abidetect.so|4096|0|liblog.so, libz.so, libandroid.so, libc.so, libm.so, libdl.so|
|x86|libimagedecoder.so|4096|0|libz.so, libandroid.so, libjnigraphics.so, liblog.so, libm.so, libdl.so, libc.so|
|x86|libmpv.so|16384|0|libm.so, libz.so, libavcodec.so, libavfilter.so, libavformat.so, libavutil.so, libdl.so, libc++_shared.so, libswresample.so, libswscale.so, libandroid.so, libavdevice.so, libOpenSLES.so, libEGL.so, libc.so|
|x86|libplayer.so|16384|0|libswscale.so, libavcodec.so, libmpv.so, liblog.so, libGLESv3.so, libEGL.so, libc.so, libm.so, libc++_shared.so, libdl.so|
|x86|libpostproc.so|16384|0|libavutil.so, libc.so|
|x86|libquickjs.so|4096|0|libm.so, libdl.so, libc.so|
|x86|libsqlite3x.so|4096|0|libdl.so, liblog.so, libc.so, libm.so|
|x86|libswresample.so|16384|0|libavutil.so, libm.so, libc.so|
|x86|libswscale.so|16384|0|libavutil.so, libm.so, libc.so|
|x86|libxml2.so|16384|0|libm.so, libdl.so, libc.so|
|x86|libyakusoku_core.so|16384|0|libdl.so, libc.so|
|x86|libzstd-kmp.so|16384|0|libm.so, libdl.so, libc.so|
|x86_64|libandroidx.graphics.path.so|16384|0|libm.so, libdl.so, libc.so|
|x86_64|libarchive-jni.so|4096|0|liblog.so, libm.so, libdl.so, libc.so|
|x86_64|libavcodec.so|16384|0|libswresample.so, libavutil.so, libm.so, libandroid.so, libmediandk.so, libz.so, libdl.so, libc.so|
|x86_64|libavdevice.so|16384|0|libavformat.so, libavutil.so, libc.so|
|x86_64|libavfilter.so|16384|0|libswscale.so, libpostproc.so, libavformat.so, libavcodec.so, libswresample.so, libavutil.so, libm.so, libc.so|
|x86_64|libavformat.so|16384|0|libavcodec.so, libavutil.so, libm.so, libxml2.so, libz.so, libc.so|
|x86_64|libavutil.so|16384|0|libm.so, libandroid.so, libdl.so, libc.so|
|x86_64|libc++_shared.so|16384|0|libc.so, libm.so, libdl.so|
|x86_64|libconscrypt_jni.so|16384|0|liblog.so, libm.so, libdl.so, libc.so|
|x86_64|libffmpegkit.so|4096|0|libavfilter.so, libavformat.so, libavcodec.so, libavutil.so, libswresample.so, libavdevice.so, libswscale.so, liblog.so, libz.so, libandroid.so, libc.so, libm.so, libdl.so|
|x86_64|libffmpegkit_abidetect.so|4096|0|liblog.so, libz.so, libandroid.so, libc.so, libm.so, libdl.so|
|x86_64|libimagedecoder.so|4096|0|libz.so, libandroid.so, libjnigraphics.so, liblog.so, libm.so, libdl.so, libc.so|
|x86_64|libmpv.so|16384|0|libm.so, libz.so, libavcodec.so, libavfilter.so, libavformat.so, libavutil.so, libdl.so, libc++_shared.so, libswresample.so, libswscale.so, libandroid.so, libavdevice.so, libOpenSLES.so, libEGL.so, libc.so|
|x86_64|libplayer.so|16384|0|libswscale.so, libavcodec.so, libmpv.so, liblog.so, libGLESv3.so, libEGL.so, libc.so, libm.so, libc++_shared.so, libdl.so|
|x86_64|libpostproc.so|16384|0|libavutil.so, libc.so|
|x86_64|libquickjs.so|4096|0|libm.so, libdl.so, libc.so|
|x86_64|libsqlite3x.so|4096|0|libdl.so, liblog.so, libc.so, libm.so|
|x86_64|libswresample.so|16384|0|libavutil.so, libm.so, libc.so|
|x86_64|libswscale.so|16384|0|libavutil.so, libm.so, libc.so|
|x86_64|libxml2.so|16384|0|libm.so, libdl.so, libc.so|
|x86_64|libyakusoku_core.so|16384|0|libdl.so, libc.so|
|x86_64|libzstd-kmp.so|16384|0|libm.so, libdl.so, libc.so|
