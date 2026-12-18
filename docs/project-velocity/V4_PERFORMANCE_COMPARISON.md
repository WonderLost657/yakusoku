# V4F · Comparative host measurements

Use [V4A](V4_INTELLIGENCE_PROCESSING_AUDIT.md) for the Gradle entry points. Compare 740d8c686 with ccbae18a3. For matched standalone probes, compile ContentTaxonomy.kt, TechnicalConfounderAnalyzer.kt and ReadingEvidence.kt from each revision using K2JVMCompiler 2.4.0 targeting JVM 17 on the domain debug test runtime classpath. Prepend each output directory to that classpath. Invoke VelocityBenchmarkTest().unified() once per fresh Java 17 process with -Xmx512m, alternating old then new three times. No Android or Python startup in the measured region.

Each cell gives the median across processes of first invocation, warm median, warm nearest-rank P95, median thread CPU (all ms), allocated bytes per invocation and GC count across 40 samples. First invocation includes class loading where applicable. Concurrent Gradle work and shared host introduce substantial timing noise. Allocated bytes are not peak memory. No device speed claim.

|Batch|V4A|V4D|
|---|---|---|
|failures8|31.279 / 0.191 / 0.282 / 0.203 / 3128 / 0|33.443 / 0.090 / 0.198 / 0.103 / 1464 / 0|
|metadata8|213.076 / 0.635 / 1.303 / 0.642 / 14648 / 0|209.188 / 0.493 / 2.188 / 0.513 / 9944 / 0|
|duplicates8|190.030 / 1.109 / 3.954 / 1.087 / 30744 / 0|155.909 / 0.880 / 1.263 / 0.867 / 25304 / 0|
|reconstruct8|250.606 / 3.272 / 7.127 / 2.466 / 75744 / 0|197.390 / 2.672 / 7.540 / 2.193 / 70304 / 0|
|failures200|0.946 / 0.770 / 4.042 / 0.722 / 49032 / 0|0.558 / 0.433 / 0.573 / 0.443 / 7432 / 0|
|metadata200|12.770 / 3.034 / 8.794 / 1.975 / 362568 / 1|15.200 / 2.195 / 4.234 / 2.161 / 244968 / 1|
|duplicates200|8.185 / 2.679 / 7.082 / 1.597 / 242064 / 0|2.026 / 1.802 / 4.097 / 1.811 / 133040 / 0|
|reconstruct200|8.805 / 3.500 / 9.663 / 2.743 / 274528 / 0|3.505 / 2.363 / 5.682 / 2.303 / 165504 / 0|
|failures1000|8.303 / 1.432 / 7.480 / 1.415 / 239368 / 0|4.832 / 1.227 / 4.041 / 1.228 / 31368 / 0|
|metadata1000|16.693 / 9.765 / 24.671 / 6.821 / 1716168 / 0|15.039 / 11.398 / 23.906 / 6.517 / 1159904 / 0|
|duplicates1000|8.485 / 5.413 / 13.081 / 4.034 / 1035800 / 0|15.163 / 3.982 / 4.926 / 3.999 / 545848 / 0|
|reconstruct1000|5.899 / 5.422 / 15.375 / 5.214 / 1017840 / 0|5.460 / 7.107 / 22.557 / 4.441 / 526032 / 0|

Failures alternate decoder and source failure events. Metadata cycles empty, repeated, unknown and changed structured labels. Duplicates reverses N reading observations plus N/2 repeats across four works. Reconstruct builds a complete reading profile from N observations. The tiny, 200-title and 1,000-observation sizes complement V1. At 1,000, metadata and reconstruction wall medians regressed despite lower allocation and CPU. Small-batch tail regressions also remain. Reject a general speedup claim.

## Native decision

No new JNI endpoint. Exact reuse eliminates SQL and decoding. The remaining database work, provenance objects, stable grouping and multilingual alias lookup are poor numeric kernels. Numeric decay is a fraction of reconstruction and cannot remove persistence. [V2](NATIVE_PARITY_AND_BENCHMARK_REPORT.md) and [V3](V3_PERFORMANCE_COMPARISON.md) already charge preparation, transfer, validation and conversion. Neither establishes a 20% end-to-end win for this path. No V4 Rust timing, fallback cost or device inference is inferred from those results. Keep the existing bounded shadow and Kotlin authority.
