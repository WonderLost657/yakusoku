# #0019 Viewing patterns crashes on native calendar rendering when leading week cells look up null in TreeMap

- 2026-12-10T15:57:31Z `issue`: Viewing patterns crashes on native calendar rendering when leading week cells look up null in TreeMap [app/src/main/java/eu/kanade/tachiyomi/ui/stats/ViewingIntelligenceContent.kt:568]
- 2026-12-10T15:57:46Z `attempt`: Skipped date-map lookup for null leading calendar placeholders and started an APK rebuild (partial)
- 2026-12-10T16:00:59Z `fix`: Rebuilt and retested on Android 35; the populated calendar renders its leading blank and activity cells without the null-key crash [docs/ytie/viewing-intelligence/screenshots/05-calendar-heatmap.png]
