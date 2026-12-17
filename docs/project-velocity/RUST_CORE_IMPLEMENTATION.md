# Velocity core · V2

The [V1 architecture](RUST_NATIVE_CORE_ARCHITECTURE.md) is implemented for one synthetic experiment. The opt-in APK carries a kept JNI class. There is no startup hook, user switch, production invocation or shadow collection. Existing ranking, storage, correction, erasure, media identity, consent and synchronization ownership are unchanged.

- `native/velocity-core` forbids unsafe code. It accepts one bounded slice of positive f64 maxima and writes normalized f32 values into a caller slice. It has no dependencies.
- `native/velocity-jni` owns registration, byte codec, validation, panic containment and temporary buffers. See [contract](JNI_SAFETY_CONTRACT.md).
- `app/src/main/java/eu/kanade/tachiyomi/velocity` contains the adapter and differential coordinator. A per-operation internal Kotlin interface stays in app during this experiment because no domain service consumes it. Kotlin's actual SemanticFeatureExtractor.buildSparseVector is the oracle. No second recommendation service or production DI binding.
- `native/fixtures/pair.txt` is a shared two-weight regression and expected result. Rust checks pure math. The JVM and Android use the same VelocityParityTest source for JNI and differential comparisons. VelocityFallbackTest uses injected failures without loading Rust.

## Why this boundary

V1 measured expensive normalization across a larger pipeline. This slice preserves Kotlin taxonomy lookup, presence, feature IDs, first occurrence order and maximum positive weight per key. The adapter mirrors that small preparation loop to avoid editing the production oracle. No case folding, text transmission, locale change, sorting or identity conversion. Only the final ordered sum of squares, square root, division and Float narrowing move. It is a deliberately small part of the observed cost. The fixed 24-feature experiment is narrower than the V1 proposal. Larger rows use Kotlin in full. Do not truncate, split or infer production equivalence.

For setup see [toolchain](NATIVE_BUILD_AND_TOOLCHAIN.md). For results see [measurements](NATIVE_PARITY_AND_BENCHMARK_REPORT.md). Removing both Gradle flags restores a Kotlin-only build. Schema 35 remains independent of native availability. Do not downgrade a live database.
