# V4B · TasteFusion measurements

The [reproduction](V4_INTELLIGENCE_PROCESSING_AUDIT.md) passed all 16 baseline tests. The same workload produced 604 active rows in the instrumented run. V1's single 320.64 ms observation was not a universal latency. These are separate one-shot host invocations in ms, not matched device distributions.

|Run|Forced 200|Same instant|One new title|Profile read|
|---|---:|---:|---:|---:|
|V1|489.03|320.64|444.61|26.24|
|V4 baseline|302.13|133.98|336.95|29.86|
|First V4 optimized run|217.97|1.34|223.48|19.95|
|First combined run|123.20|0.24|168.83|15.51|
|Signed 8457|77.95|0.23|111.64|13.51|

The first optimized unchanged branch took 0.284 ms median and 0.559 ms P95 for 40 further calls. It checks a generation and settings with zero intelligence SQL reads. On a miss read active evidence once, avoid the second ledger lookup, unresolved and baseline queries and summary construction. Use existing 256-key queries for library titles without evidence and hierarchical reads for character keys. The empty library fixture avoids both bulk content reads. Query differences come from the call path. No SQLite tracing or separate GC attribution for this integration test. No claim of 2–3× complete reconstruction or production hit rate. See [validity](TASTEFUSION_INCREMENTAL_ARCHITECTURE.md) and [host probes](V4_PERFORMANCE_COMPARISON.md).
