# #0083 RecommendationCatalogScaleTest latency assertion line 564 failed under loaded full Android suite

- 2026-12-13T16:44:07Z `issue`: RecommendationCatalogScaleTest latency assertion line 564 failed under loaded full Android suite
- 2026-12-13T17:06:20Z `attempt`: Shared eight regexes and deferred root parsing. Same thresholds. Targeted run still failed at 200 candidates, p95 555.642 ms vs 500 ms. (partial)
- 2026-12-13T17:10:42Z `attempt`: Standalone unchanged latency method after packaging passed at N=500 median 111.082 ms and p95 325.905 ms. Gradle variability remains open. (partial)
- 2026-12-18T07:25:42Z `attempt`: V3 legacy LocalAnimeRecommendationEngine latency passed in combined selection and two single-worker reruns. At 500 rows P95 219.022, 105.847 and 95.648 ms. Distinct from TasteRank path. Keep open. (partial)
- 2026-12-18T13:05:53Z `attempt`: V4H 3be691df1 mixed selection reproduced RecommendationCatalogScaleTest LATENCY failure. Preserve limits. Run same test separately after build. (failed)
- 2026-12-18T13:13:18Z `attempt`: Unmodified RecommendationCatalogScaleTest.LATENCY passed alone with one worker at 3be691df1. Mixed N=29 P95 687.826516 ms failed. Leave intermittent #0083 open. (partial)
- 2026-12-19T07:33:11Z `attempt`: V8 independent 512 MiB JVM N=500 P95 51.266/53.222/57.870 ms after assembly, 136.067 during dexing, mixed 401.158. Limits unchanged. No causal closure. (partial)
