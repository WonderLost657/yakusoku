# Differential replay

Follow [workspace setup](PYTHON_YTIE_ARCHITECTURE.md). The JVM fixture exchange used here had SHA-256 `18b98ee81db6152a9f16c5752c1d8a5730005572aea653cb12aa33a18fb34f7e`. Compare decoded fields, not JSON object order. Production remains the authority.

## Python versus Kotlin

24 synthetic cases span the six existing evaluation scenarios, 100/240/500/1,000/5,000 manga rows, empty input, cold and projected profiles, strict dub, rewatch and all eight contexts. They exercise conflicting evidence, hard exclusion, negative affinity, confidence, characters, nonzero conditionals, duplicate library replacement, missing metadata, Unicode titles, ties, quality endpoints and franchise diversity. Source transfer on and off uses the same Kotlin inputs. The JVM exporter separately requires requested learned mode without an artifact to return identical ranked rows with ML inactive.

[Checks](../../ytie/test_reference.py) compare ordered post-dedup, retrieved and eligible IDs, counts, complete selected candidates including channels, explanation inputs, MMR adjustments and all 64 features. Recompute sparse vectors and normalized weights for the 5,000-row fixture exactly. Statistical fields and model features allow absolute error at most 3e-7, with no order or discrete tolerance. JSON Floats are restored to binary32 before calculations. The duplicate invariant uses 100 seeded samples. All passed. This is fixture coverage, not proof of equivalence for every provider string or platform Unicode version.

## Kotlin and Rust

[Comparison driver](../../ytie/compare.py) creates temporary JVM test sources. It reads the original engine, taxonomy, extractor, reading adapter and reranker from 10b6603fc, reuses unchanged dependencies, and substitutes a [host adapter](../../ytie/HostMmr.kt) only in the second experimental copy. Every timed result must equal the optimized Kotlin result, including explanations, pool stats, scores, ranks, channels, adjustments and revision. Timings exclude this equality check.

The [Rust example](../../native/velocity-jni/examples/mmr.rs) is an explicit Cargo example target. A single call receives a four-word header (limit, franchise cap, lambda, floor) and at most 120 sorted rows, each 53 Int words (score, novelty, root ID, tie rank, length, 24 ID/Float pairs). Kotlin supplies tie order, dense local IDs and sorted candidates. The example accepts nonblank roots and up to 24 sparse entries per row. JNI checks lengths before allocating, copies once per direction, bounds all fields and catches unwinding. Negative status, invalid indices, duplicate outputs or invalid adjustments fail the experiment. Successful output consists of index and adjustment pairs. The return value records kernel nanoseconds. No database, shared native state, Android symbol registration or persistent model.

This synchronous test process has no app lifecycle. No V3 device endpoint is shipped. A later production proposal must use the full [V2 safety contract](JNI_SAFETY_CONTRACT.md), including background admission, cancellation, owner and consent fences, rejection of stale work and Kotlin fallback. V2 sparse JNI host parity still passes. The V2 device procedure proves only V2 capabilities.

## Final replay

The [host replay tests](../../ytie/ReplayTest.kt) passed exact result equality on all 24 exchanges for the historical Kotlin and JNI variants against current Kotlin. The mixed metadata control also passed across four refreshes, including 160 ordered genre keys, changed synopsis, tags, format, missing metadata and timestamps. The model check trained both synthetic families, validated their research envelopes, and compared three residual predictions per family against direct Kotlin inference with absolute tolerance 1e-7. No production artifact was created. Training mechanics and inference parity give no evidence of recommendation quality.
