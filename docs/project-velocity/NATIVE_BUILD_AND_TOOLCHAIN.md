# Native builds

Use Linux x86_64, JDK 17, repository Gradle wrapper, Android SDK 36, build tools 35.0.1 and side-by-side NDK 27.1.12297006. This host used rustc 1.99.1 (58cf8f9c3, LLVM 23.1.1). The Rust override applies inside native/. The Linux script selects the NDK API 26 clang driver for each target. Other build hosts require a host-toolchain path change. No runtime download or network dependency.

```sh
cd native
rustup toolchain install 1.99.1 --profile minimal --component clippy,rustfmt --no-self-update
rustup target add aarch64-linux-android armv7-linux-androideabi i686-linux-android x86_64-linux-android
cargo fetch --locked
cargo fmt --check
cargo clippy --offline --locked --all-targets -- -D warnings
cargo test --locked --offline --release
cargo run --locked --offline --release --example timing
cd ..
./gradlew --offline --max-workers=2 :app:testVelocityHost
VELOCITY_BENCH=1 ./gradlew --offline --max-workers=2 -PvelocityHost=true :app:testDebugUnitTest --tests '*Velocity*Test' --rerun
./gradlew --offline --max-workers=2 -PvelocityNative=true :app:assembleDebug
```

Warm the existing Gradle dependency cache first. The rustup self-updater reported a permissions error after installing the toolchain here. All four targets were independently verified. The commands above skip self-update. Pin Cargo.lock with checksums (SHA-256 23a15bb78edcf3d3a52a3f7c94a3081989301284dcae163bb98167dbee4842e7). JNI 0.21.1 uses default features with no JVM invocation runtime. Cargo metadata for Android lists MIT options for all third-party packages, with Unicode-3.0 also required for unicode-ident in the proc-macro chain. Review notices and advisories before distribution. No external crates in the core.

The opt-in task builds arm64-v8a, armeabi-v7a, x86 and x86_64 respectively. ARMv7 uses armv7a-linux-androideabi26-clang. BuildVelocity declares the native sources, script, pins and NDK revision. AGP consumes each generated directory for the matching variant. An unavailable toolchain or offline package fails the build. Remove both properties for normal Kotlin builds. Host tests use the local Linux shared object. Android tests require velocityNative. App clean removes Android outputs. Run cargo clean inside native/ separately to reset host outputs.

Release profile for all packaged libraries uses optimization 2, line tables, unwind and default Cargo LTO behavior. No explicit cross-crate LTO, CPU-specific instructions or fast-math. This is a conservative starting point. No claim of optimal speed or size. Strip only the packaged copy. Keep app/build/velocity/debug/<abi>/cargo/<target>/release/libyakusoku_core.so outside the APK before clean. Archive by source, ABI and build ID. Link with a SONAME, SHA-1 build ID and 16 KiB LOAD alignment. No additional C++ runtime.

Repeat a clean link using a new output directory and compare hashes.

```sh
ndk="$ANDROID_HOME/ndk/27.1.12297006"
bash native/android.sh "$ndk" arm64-v8a "$PWD/app/build/velocity/repro"
sha256sum app/build/generated/jniLibs/buildVelocityDebugarm64-v8a/arm64-v8a/libyakusoku_core.so app/build/velocity/repro/jni/arm64-v8a/libyakusoku_core.so
bin="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
so=app/build/velocity/repro/cargo/aarch64-linux-android/release/libyakusoku_core.so
"$bin/llvm-readelf" -lW -d -n "$so"
"$bin/llvm-nm" -D --defined-only "$so"
"$bin/llvm-addr2line" -Cf -e "$so" 0x195fc
"$bin/lldb.sh" --batch -o "target create $so" -o "image lookup -a 0x195fc"
```

On build ID 55cad865b56e55eb4477873e4ec3cc03cdfe7642 both tools resolved synthetic PC 0x195fc to JNI_OnLoad at lib.rs line 29. Use lldb.sh to find the bundled Python libraries. The only defined dynamic export was JNI_OnLoad. This checks symbolication without inducing a crash.
