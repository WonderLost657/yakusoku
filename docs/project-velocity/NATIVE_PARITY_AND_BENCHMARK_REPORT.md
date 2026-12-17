# Sparse vector parity and cost · Host only

**Keep Kotlin.** At 240 rows the Kotlin median was 0.237 ms. The equivalent native route took 0.567 ms including conversions. At 5,000 it took 19.453 ms versus 7.176 ms in Kotlin. Output conversion alone reached 11.347 ms median. The fixed-width, padded wire and extra maps swamp this small kernel. No device speedup, full catalogue parity or production acceptance follows.

Linux 7.0.0-48-generic x86_64, i7-5600U, 15 GiB RAM, Gradle 8.13 JDK 17 debug unit-test JVM, Rust 1.99.1 release opt-level 2. One shared host under build load. Ten warmups then 40 observations in fixed order per cell. Median averages the two central samples. P95 is nearest rank 38. No controlled governor, independent process repetitions or confidence intervals. Comparisons are diagnostic only. See [commands](NATIVE_BUILD_AND_TOOLCHAIN.md). Raw JVM output is in the VelocityParityTest XML after a benchmark run.

## Median / P95 in microseconds

|Rows|Kotlin|Prepare|Pack|Empty JNI|Batch JNI|Unpack|Native total|Shadow|
|---:|---:|---:|---:|---:|---:|---:|---:|---:|
|0|4.803/5.335|2.580/3.315|6.187/8.651|3.092/3.957|2.110/2.658|4.152/5.015|10.871/13.015|101.571/138.707|
|1|5.673/7.225|4.424/8.097|5.395/7.679|2.064/2.865|1.329/2.034|4.133/6.523|12.219/18.738|79.803/128.310|
|100|87.915/176.706|44.547/86.887|26.328/53.414|3.832/8.708|15.501/26.086|124.403/223.336|199.642/373.776|488.367/840.084|
|240|237.096/349.166|116.839/200.964|84.829/151.689|5.994/11.660|43.533/64.535|330.339/518.838|566.787/933.685|1133.805/1736.271|
|1000|1671.118/3460.882|819.281/985.222|654.905/755.921|11.303/14.518|259.981/284.589|2432.598/3023.828|4177.613/4988.205|7768.348/11626.017|
|5000|7175.564/10449.453|3683.770/4443.974|3126.009/9896.959|13.504/15.317|1318.404/2004.741|11347.260/14754.787|19452.994/27566.114|34075.536/54593.375|

Each row uses Action and Drama observations. Preparation computes positive maxima. Pack includes input allocation. Empty JNI includes two array copies and envelope validation. Batch JNI uses preallocated arrays and includes copies, codec and calculation. Unpack reconstructs and validates maps. Native total includes preparation through materialization inside the worker. Shadow includes coroutine coordination, both implementations and exact comparison. Do not sum separately measured samples. The first explicit host load plus handshake was 1.961 ms once. A separate -Xcheck:jni JVM measured 5.582 ms once. Neither measures Android startup.

Release Rust-only preallocated pair probe in ns per batch, independent process, same warmup and sample counts. Inputs are 0.375 and 0.5 with outputs 0.6 and 0.8. This isolates arithmetic on two positive weights and excludes Kotlin metadata and transfer. It is not a speedup denominator.

|Rows|Median|P95|
|---:|---:|---:|
|0|42|54|
|1|70|80|
|100|1884|2061|
|240|4412|4759|
|1000|18603|19121|
|5000|92149|124557|

V1's broader domain probe was also rerun. At 5k normalization median was 29.274 ms with 41,377,416 allocated bytes per call. Prebuilt rank was 11.424 ms and full catalogue 36.015 ms with 46,353,520 bytes. Independent probes are not a decomposition. V2's largest pair of wire arrays is 1,480,104 bytes plus another such pair in Rust. Kotlin temporary objects and peak PSS were not measured for V2. No production memory claim.

## Evidence boundaries

- Fixture pair SHA-256 b995bc406e9b4c61806d0da212a7ff1ca2b57a05db8a05e6268d94c4e463c8d7, wire/algorithm/taxonomy 1. Run VelocityParityTest with seed 108. Compare the production Kotlin method against real Linux JNI across 0, 1, 100, 240, 1,000 and 5,000 rows and a 5,000-row randomized batch of 0–24 observations. Includes missing, uncertain, negated, duplicates, unknown IDs, composed and decomposed Unicode and non-BMP keys. Titles and account identifiers never enter the wire. Exact ordered comparison passed with zero observed Float differences. Out-of-range/NaN, truncated, null, aliased, incompatible and oversized requests are separate checks.
- Rust host tests cover pair arithmetic, boundary lengths, malformed headers, padding, nonfinite values and controlled panic conversion. JVM fault injection covers version/capability, linker failure, denied initialization, mismatch, invalid output, resource rejection, stale generation, concurrent work and cancellation. A separate host process with an empty library path returned MISSING twice. No Android JNI execution, hardware benchmark, sanitizer or minified smoke result is claimed.
- Revisit reuse of prepared vectors and only then a larger fused batch with compact sections. Apply the [acceptance contract](VELOCITY_ACCEPTANCE_CONTRACT.md) against the best Kotlin control.
