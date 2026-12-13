# #0063 Statistics calendar uses 40 dp interactive cells and activity chart divides by zero for all-zero values

- 2026-12-13T05:28:12Z `issue`: Statistics calendar uses 40 dp interactive cells and activity chart divides by zero for all-zero values [app/src/main/java/eu/kanade/tachiyomi/ui/stats/ViewingIntelligenceContent.kt:680]
- 2026-12-13T05:29:01Z `attempt`: Clamp chart scale to at least one and give interactive calendar cells 48 dp with weekday headings and horizontal scrolling. (partial)
- 2026-12-13T10:18:03Z `fix`: Verified activity charts clamp scale and actual-date calendar uses 48 dp cells via StatisticsPresentationTest (3/3) and APK build.
