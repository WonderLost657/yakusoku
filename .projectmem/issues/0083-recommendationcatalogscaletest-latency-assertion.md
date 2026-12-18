# #0083 RecommendationCatalogScaleTest latency assertion line 564 failed under loaded full Android suite

- 2026-12-13T16:44:07Z `issue`: RecommendationCatalogScaleTest latency assertion line 564 failed under loaded full Android suite
- 2026-12-13T17:06:20Z `attempt`: Shared eight regexes and deferred root parsing. Same thresholds. Targeted run still failed at 200 candidates, p95 555.642 ms vs 500 ms. (partial)
- 2026-12-13T17:10:42Z `attempt`: Standalone unchanged latency method after packaging passed at N=500 median 111.082 ms and p95 325.905 ms. Gradle variability remains open. (partial)
- 2026-12-18T07:25:42Z `attempt`: V3 legacy LocalAnimeRecommendationEngine latency passed in combined selection and two single-worker reruns. At 500 rows P95 219.022, 105.847 and 95.648 ms. Distinct from TasteRank path. Keep open. (partial)
