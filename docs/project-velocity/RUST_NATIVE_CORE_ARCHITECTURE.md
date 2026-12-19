# V1E · Native core design only

The proposal below is the historical V1 design. See [V2 implementation](RUST_CORE_IMPLEMENTATION.md) for the limited experiment and [build instructions](NATIVE_BUILD_AND_TOOLCHAIN.md).

No shipping migration authorized. The experiment should answer whether a batch can beat optimized Kotlin **after** both conversions on representative ARM64 hardware. Keep offline statistical ranking available. See [matrix](MIGRATION_CANDIDATE_MATRIX.md), [boundary](JNI_INTERFACE_DESIGN.md) and [oracles](KOTLIN_RUST_PARITY_CONTRACT.md).

## Smallest foundation

Proposed `native/Cargo.toml` workspace, locked toolchain and Cargo.lock. `velocity-core` is a safe, Android-free library. Start with one deterministic test operation. Add modules for candidates/rank, evidence/fusion, taxonomy and aggregates only after individual gates. No runtime, network, storage, user state or worker pool. `velocity-jni` builds `libyakusoku_core.so` as cdylib. Keep byte codec and errors testable on host. Only this crate touches JNI. Forbid unsafe in core, review every unsafe precondition and lifetime in bridge.

Prefer direct JNI via a pinned minimal JNI crate and a small Kotlin object with static external methods. Register on load with exact descriptors and keep the entry class/methods under shrinking. Check registration failure. UniFFI could reduce boilerplate on a large evolving API, but adds generation, runtime and lowering/lifting costs to a handful of buffer calls. Reassess only on measured maintenance pressure. No JNA, embedded Python, second SQLite connection or Rust service.

One domain interface per accepted operation, for example `RankKernel.rank(snapshot): RankOutcome`, behind the existing coordinator. Kotlin wraps the current engine, Android adapter packs immutable validated arrays. App orchestration owns dispatcher, profile checks, cancellation, cache and explanation strings. Kotlin stays authoritative for Compose, Cinematic Noir, Duality, Voyager, Firebase, SQLDelight, WorkManager, package trust, Aniyomi APIs, MPV, reader, notification routing and privacy. Preserve source and database ownership across upgrades.

## Toolchain and build proposal

- AndroidConfig specifies min 26, compile/target 36, NDK 27.1.12297006 (installed), build-tools 35.0.1 and JDK 17. Host rustc 1.99.1, only x86_64-unknown-linux-gnu installed. No Android link or 16 KiB evidence. Pin a verified stable release and checksums after a clean CI trial. Use NDK LLVM API 26 clang linkers and llvm-ar. Validate the NDK revision on both 4 and 16 KiB page devices. Require compatible ELF LOAD alignment and ZIP alignment, including dependencies.
- ARM64 first `aarch64-linux-android`, then `armv7-linux-androideabi`, `i686-linux-android` and `x86_64-linux-android` for existing splits. Map to arm64-v8a, armeabi-v7a, x86 and x86_64 respectively. Use armv7a-linux-androideabi26-clang for ARMv7. Never require unsupported CPU extensions. Universal and split APKs must still work on every advertised ABI. Explicit Kotlin-only variants permitted during evaluation.
- Future Gradle tasks `testVelocityHost`, `buildVelocity<Variant><Abi>`, `verifyVelocityArtifacts` and `connectedVelocityParity`. Register generated jniLibs under build output per variant/ABI, never source directories. Declare source tree, flags, lockfile, compiler/NDK, target and build profile as inputs. Isolate target dirs, wire merge dependency, keep Kotlin-only path buildable without Cargo. CI alongside existing spotless, assembleRelease and testReleaseUnitTest.
- Locked Cargo builds, cached verified dependencies, offline repeat after fetch. Prefer std, reject unaudited build scripts, floating revisions, extra runtimes and duplicated crypto. Review licenses, advisories, transitive footprint and unsafe changes. Compare two clean builds with path remapping and deterministic inputs. Store tool versions and artifact hashes.
- Require host tests, fmt, clippy, codec fuzzing, sanitizer runs where supported, device differential suite, minified load smoke and disabled-library builds. Inspect machine, SONAME, exports, min API imports, dependencies, section sizes and build IDs with NDK llvm-readelf. Verify signed split contents, no duplicate C++ runtime, zipalign, signature, compressed/uncompressed delta and install/upgrade. Archive private unstripped objects by SHA/ABI/build ID, strip packaged copy, prove offline LLDB and llvm-addr2line/ndk-stack symbolication on a synthetic fault. Use authorized local tombstones only. No telemetry.

## Rollout and retirement

Default Kotlin. Lazy capability check outside startup. Synthetic or specifically authorized local shadow, no duplicated writes or event capture. Then explicit experimental variant, then small reversible rollout only after gates. Rollback uses local disable or Kotlin-only rebuild with identical persisted formats. A process crash cannot be caught by fallback.

Keep both implementations through at least two accepted release candidates including an upgrade, all ABIs, failure injection, physical latency/memory gates and rollback rehearsal. Retire production duplication only when stable differential evidence, maintenance review and an independent safe disable path exist. Preserve test oracle and versioned fixtures. If the operation is essential and no safe fallback exists, keep Kotlin or abandon the port.

## V3 boundary

The [host-only diversity example](TASTERANK_CROSS_LANGUAGE_PARITY.md) measures batch selection after Kotlin establishes identity, eligibility and scores. Android protocol v1, registration, cancellation, generation fences and fallback remain unchanged. Never call the example as a device API.

## V7 runtime checkpoint

V7 verifies 16384-byte minimum LOAD and aligned ZIP entries for yakusoku_core in all four debug splits. Keep production disabled. See [runtime limits](ANDROID_JNI_ACCEPTANCE_REPORT.md).
