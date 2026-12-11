# #0035 Statistics overview chart gives unequal date gaps equal spacing and calendar rows do not align to weekdays

- 2026-12-11T07:25:19Z `issue`: Statistics overview chart gives unequal date gaps equal spacing and calendar rows do not align to weekdays [app/src/main/java/eu/kanade/tachiyomi/ui/stats/ViewingIntelligenceContent.kt:530]
- 2026-12-11T07:27:46Z `attempt`: Filled missing dates in the preview and aligned calendar cells to weekdays; focused tests added. [app/src/main/java/eu/kanade/tachiyomi/ui/stats/ViewingIntelligenceContent.kt] (partial)
- 2026-12-11T07:35:52Z `fix`: StatisticsPresentationTest verifies gaps and 28-day limit; preview aligns dates to weekdays and renders zero days. [app/src/main/java/eu/kanade/tachiyomi/ui/stats/ViewingIntelligenceContent.kt]
