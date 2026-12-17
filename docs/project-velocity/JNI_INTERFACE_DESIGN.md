# V1E · Proposed JNI v1

The implemented subset and stricter operation limits are in the [V2 safety contract](JNI_SAFETY_CONTRACT.md).

One lazy `capabilities()` handshake returns ABI protocol range, supported operation bits and algorithm/taxonomy digest. Mismatch disables only the affected operation. One synchronous `execute(input: ByteArray, output: ByteArray): Int` per logical batch on a bounded compute dispatcher. Nonnegative result is written length. Negative codes distinguish incompatible, malformed, too large, cancelled, unavailable and internal. No per-item calls, retained contexts, object callbacks or open native handles.

## Wire and resource contract

1. Little-endian header with magic, protocol, opcode, flags, payload bytes, record count, section count, algorithm and taxonomy revisions. Section table contains type, offset, stride and count. Use fixed u32 indexes, i64 timestamps and durations, IEEE f32/f64 matching Kotlin, explicit presence masks and length-prefixed UTF-8 only where unavoidable. Use request-local ordinals for keys and features, separate canonical tie-order ordinals computed with Kotlin comparison. Never rely on map iteration order or UTF-8 byte order to mirror JVM ordering.
2. Prototype limits for validation, subject to measurement. Start with 5,000 candidates, 128 features each, 32 sections, 8 MiB input, 1 MiB output and 32 MiB scratch per call, one active native call per process. Larger legal pools stay on Kotlin. Do not split global ranking or truncate features. Bound pending work by replacing obsolete screen requests. Measure combined JVM/native peak including copies.
3. Validate sizes before allocating on both sides. Check multiply/add, narrowing and offset end, count×stride, bounds and overlap, alignment-independent reads, valid masks, unique required sections, known enum values, feature IDs, valid UTF-8 and finite numbers. Reject malformed extension input before compute. Cap loops and decoded lengths. No raw URLs, secrets, queries, page text, images, provider tokens or account identifiers.
4. Read via JNI array region copy to owned memory, release JNI references on return. No pinned critical sections, pointer casts into unaligned storage or sharing JNIEnv across threads. Reserve scratch fallibly with explicit budget, deterministic accumulation and checked counters. RAII drops all owned buffers on every return. No global profile state. Output copied only on success. For small pools compare copies with pure Kotlin before considering direct buffers.
5. Return typed indices, eligibility, score components and explanation reason IDs. Check version, byte count, cardinality, no duplicate or out-of-range indices, valid eligibility, finite bounded scores, legal ordering, explanation IDs and strict exclusions. Verify original slot, generation, request, revision and deletion epoch again before publication. Never write partial results.

## Cancellation and failures

Kotlin performs owner, consent and cancellation checks before packing, dispatch, after return and before committing. Bind work to the screen or worker job. A synchronous native call is not interrupted by coroutine cancellation. In v1 bound work, drop late output and avoid starting stale jobs. Chunk only independently composable aggregates, checking cancellation between batches. If device cancellation latency misses the budget, keep Kotlin until a tested cooperative scheme exists.

Use unwind-enabled builds and catch panics inside every exported boundary including initialization, with no user data in panic text. Return a fixed status without allocating on the error path. Audit pending JNI exceptions before further JNI calls. Propagate VM errors and cancellation. No exceptions or unwinding through JNI. Out-of-memory abort, signal or memory corruption can terminate the process. Test those in an isolated process only.

Missing library, unsupported capability, recoverable resource limit or rejected output may rerun the original validated snapshot once in Kotlin if still current. Invalid external data fails validation on both paths. Do not retry stale requests, swallow cancellation or silently return empty rankings. Disable faulty native operation for the process after internal failure or parity mismatch. Log at most local status codes in diagnostics. No network fallback.

Test malformed lengths, integer edges, truncated sections, NaN, aliases, unknown revisions, missing symbols, denied load, concurrent cancellation, erase, low memory and invalid output. Require identical results and bounded memory after repeated success/failure cycles.
