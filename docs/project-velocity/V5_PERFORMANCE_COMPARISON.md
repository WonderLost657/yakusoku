# V5 host comparisons

Intel i7-5600U, Linux x86-64, 14 GiB visible RAM, JDK 17, offline debug, Python SQLite 3.46.1. Synthetic data only. Times in ms. Each cell gives first / warm median / nearest-rank P95 of 25 subsequent calls. First includes statement or JVM warm-up but is not OS cold start. Shared host and JVM compilation affect tails. No physical Android inference.

## SQLite

Run `python3 ytie/storage.py` from root. Full fresh schema, ANALYZE, reopen, one read transaction per sample, fd4618af6 first and current second. Shared page cache can favor the second series. CPU column gives mean process ms across 26 calls. Rows are returned rows, not visited pages. Half the titles are favorites. Three evidence rows per title. Each ten events add one viewing session and one reading observation. Time range checks include full and last 30 days. The scales cross a single bind, ordinary 50-key writes, the 200-key boundary and two full chunks plus one. The [V1 stress run](PERFORMANCE_BASELINE.md) covers the million-event case.

|Events / titles|Operation|Queries and rows V4 / V5|V4|V5|CPU V4 / V5|
|---|---|---|---|---|---|
|1000 / 10|window|1/1 vs 1/1|6.8829 / 0.218 / 0.2525|0.1125 / 0.0288 / 0.0303|0.3171 / 0.0332|
|1000 / 10|storage|7/7 vs 1/1|0.7637 / 0.5025 / 0.6203|0.4647 / 0.2973 / 0.5431|0.5141 / 0.308|
|1000 / 10|page|1/10 vs 1/10|0.5003 / 0.2096 / 0.3575|0.349 / 0.185 / 0.2414|0.2371 / 0.1988|
|1000 / 10|batch|1/1 vs 1/1|0.1736 / 0.0397 / 0.0441|0.1273 / 0.0391 / 0.0429|0.0467 / 0.044|
|10000 / 100|window|1/1 vs 1/1|1.1096 / 0.9439 / 1.0155|0.056 / 0.0201 / 0.0211|0.9597 / 0.0223|
|10000 / 100|storage|7/7 vs 1/1|2.4658 / 2.1455 / 2.4646|1.5459 / 1.2722 / 1.3694|2.2099 / 1.291|
|10000 / 100|page|1/10 vs 1/10|0.5257 / 0.1622 / 0.2637|0.1623 / 0.093 / 0.1185|0.1927 / 0.0999|
|10000 / 100|batch|50/50 vs 1/50|0.4291 / 0.3561 / 0.7853|0.3465 / 0.1809 / 0.3035|0.4191 / 0.207|
|50000 / 500|window|1/1 vs 1/1|5.9695 / 4.7398 / 8.4102|0.1302 / 0.031 / 0.038|5.319 / 0.037|
|50000 / 500|storage|7/7 vs 1/1|11.9443 / 12.3005 / 14.1411|8.1306 / 8.0076 / 9.1931|12.4922 / 8.0849|
|50000 / 500|page|1/10 vs 1/10|0.9068 / 0.3748 / 0.5441|0.2085 / 0.1004 / 0.1172|0.4158 / 0.1081|
|50000 / 500|batch|200/200 vs 1/200|1.5097 / 1.3091 / 1.6841|0.7825 / 0.6494 / 0.6935|1.3645 / 0.6586|
|200000 / 2000|window|1/1 vs 1/1|21.3596 / 19.331 / 21.8753|1.6179 / 1.3783 / 2.141|19.7905 / 1.5234|
|200000 / 2000|storage|7/7 vs 1/1|50.7734 / 50.5967 / 69.528|39.7377 / 42.8058 / 50.8978|56.3262 / 41.4453|
|200000 / 2000|page|1/10 vs 1/10|4.4744 / 3.31 / 3.4896|0.4964 / 0.2518 / 0.2626|3.3674 / 0.2634|
|200000 / 2000|batch|401/401 vs 3/401|4.1133 / 2.5203 / 3.5922|1.2278 / 1.1221 / 1.5175|2.7389 / 1.185|

## Full matcher and durable repository calls

Matcher uses a verified alias, a raw-edition conflict, reordered creators and numbered misses. Allocations are median thread bytes including probe overhead, not peak heap. Separate host test JVMs. No reliable Android peak memory data.

EventComparisonTest alternates invocation order on two temporary Robolectric API 28 databases. Same deterministic IDs and timestamps. Includes validation, dispatch, serialization, insert, aggregate read/merge/write and commit. Excludes fixture construction, worker scheduling and UI. One transaction per call in both versions. Compares aggregate sets and storage summaries after each scale.

|Workload|V4|V5|Median bytes V4 / V5|
|---|---|---|---|
|Match 10|135.664 / 2.825 / 14.254|2.283 / 0.518 / 2.516|173688 / 41856|
|Match 50|6.381 / 2.814 / 16.876|0.832 / 0.959 / 4.243|414440 / 103728|
|Match 200|8.905 / 8.718 / 13.973|3.194 / 2.978 / 8.354|1316064 / 336272|
|Match 500|26.782 / 25.059 / 48.519|7.658 / 3.481 / 8.555|3049688 / 801376|
|Write 1|3082.306 / 5.390 / 11.134|107.396 / 5.397 / 10.713|unmeasured|
|Write 50|81.681 / 52.148 / 72.590|32.009 / 19.738 / 48.787|unmeasured|
|Write 200|132.437 / 107.331 / 185.503|45.281 / 32.812 / 69.202|unmeasured|
|Write 401|220.610 / 119.548 / 343.259|118.102 / 65.705 / 189.230|unmeasured|

## Interpretation

- The retained bounds query fell from 19.331 to 1.378 ms at 200k events. This measures one health metric. No whole-screen or seven-group speedup inferred. The canonical page returned ten rows at each scale with 20% local-only background sessions. Denser canonical populations can differ.
- The initial loaded run regressed at 10k for storage. The final standalone run improved, but payload length still requires a scan. See [initial costs](V5_DATA_PROCESSING_AUDIT.md).
- One-event writes were effectively flat with a 0.007 ms median regression. First V4 write pays shared Robolectric startup. At 50 and 200 keys warm medians improved 2.64× and 3.27×. At 401 keys the 1.82× gain misses the 2× aspiration. A separate mixed 5,000-event run took 1,429.86 ms for 100 batches of 50. No comparison across different fixtures.
- At 500 candidates allocated bytes fell 73.7%. Allocation is not peak memory. Baseline and final matcher JVMs had different build load and prior warm-up. Treat ratios as directional. No peak-memory or emission-rate target certified. The [flow test](CACHE_AND_REACTIVE_FLOW_OPTIMIZATION.md) recorded three snapshots. MangaCatalogueTest verified five fetches for two concurrent consumers, a subsequent hit and expired fallback. Existing 100–5,000 catalogue and unified reference probes remain separate from the SQL samples.
