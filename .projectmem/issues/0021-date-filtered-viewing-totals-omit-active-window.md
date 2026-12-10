# #0021 Date-filtered viewing totals omit active-window intersections from sessions crossing range bounds

- 2026-12-10T20:45:25Z `issue`: Date-filtered viewing totals omit active-window intersections from sessions crossing range bounds [app/src/main/java/eu/kanade/tachiyomi/data/viewing/ViewingIntelligence.kt]
- 2026-12-10T20:54:31Z `attempt`: Added crossing-session UTC window clipping to overview and SQL page query; Gradle verification pending. [app/src/main/java/eu/kanade/tachiyomi/data/viewing/ViewingIntelligence.kt] (partial)
- 2026-12-10T22:37:30Z `fix`: Clipped crossing sessions to half-open UTC range intersections in overview and SQL pages; ViewingMetricsTest passes all 5 cases including timezone-date bounds. [app/src/main/java/eu/kanade/tachiyomi/data/viewing/ViewingIntelligence.kt]
