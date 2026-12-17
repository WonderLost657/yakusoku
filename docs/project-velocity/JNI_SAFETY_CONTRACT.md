# JNI v1 · Sparse normalization

JNI_OnLoad returns JNI 1.6 only after registering static capabilities ()J and execute ([B[B)I on eu/kanade/tachiyomi/velocity/VelocityJni. @Keep protects registration. The constant handshake has no fallible work. It encodes protocol min/max as 8-bit fields then operation mask, algorithm and taxonomy revisions as 16-bit fields, all one. Require exact match for this single prototype. No raw identifiers or string sections.

All fields are little endian. Header consists of 13 u32 values in order.

```
0x314b4159 1 1 0 payloadBytes rows 1 1 1 sectionType 52 stride rows
```

Protocol and operation are one, flags zero. One contiguous section begins at offset 52. Its count must equal rows. Revision pair 1/1 identifies this numeric contract. Input type 1 has stride 196, output type 2 stride 100. A u32 active count precedes 24 f64 weights or 24 f32 results. Unused bytes must be zero. Positions refer only to the corresponding Kotlin map in insertion order. Empty rows and empty batches are valid. Check exact lengths, count ≤24, finite positive weights ≤1, nonzero norm for nonempty rows. Reject NaN, infinity, subnormal inputs that lose the entire norm, extra bytes, aliasing, nulls or unknown fields. Validate cardinality, padding, finite results in [0,1], ordered keys and exact Float equality against Kotlin. This is stricter than V1 numeric tolerances.

Length caps follow from at most 5,000 rows. Before allocation both arrays are limited to 980,052 and 500,052 bytes respectively. Products are computed only after checking these bounds, including on 32-bit targets. Two fallibly reserved owned buffers plus a fixed row scratch fit within V1's 32 MiB native budget. This excludes VM, Kotlin, stack runtime and library overhead. The only unsafe block reborrows a byte slice as signed JNI bytes with identical alignment, length, validity and exclusive lifetime. Array region copies only. No handles, retained references, JVM callbacks, pinned arrays, threads or shared environment. Output copy follows full validation and computation. JNI errors return directly without another JNI call. Pending Java exceptions propagate.

Nonnegative status is exact output length. -1 incompatible, -2 invalid, -3 size/resource, -4 reserved cancellation, -5 reserved unavailable, -6 internal. Unwind guards contain recoverable Rust panics at registration and execution. Registration failure yields JNI_ERR. No dynamic error text is returned. No recovery guarantee for aborts, signals, VM failure, OOM or memory corruption. Do not inject process faults in a user session.

compareVectors runs on Dispatchers.Default with a process-wide try-lock for one native comparison. Busy, oversized or disabled requests keep the already computed Kotlin result. No native queue or retry. The shared session caches load failure. A transient limit rejects just that run. Bad output, internal failure, incompatible symbols or disagreement disable the session. Diagnostics consist of local status values only. No payload logging or telemetry.

Use immutable caller-owned snapshots. The required current predicate must compare captured slot, profile generation, request, consent, revision, deletion and correction epochs. Check at entry, after reference, before and after synchronous JNI, and before return. Cancellation cannot interrupt the call. Drop obsolete results and check ownership again atomically at any future publication. V2 has no publication or side effects. Only synthetic fixtures use this path. Live wiring needs separate review.
