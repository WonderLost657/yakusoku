# #0039 Phase 5.1 acceptance: global correction clearing removes same-feature explicit polarity; verify intended scope and user-visible behavior

- 2026-12-11T07:53:15Z `issue`: Phase 5.1 acceptance: global correction clearing removes same-feature explicit polarity; verify intended scope and user-visible behavior [app/src/main/java/eu/kanade/tachiyomi/data/tastefusion/TasteFusionPipeline.kt:340]
- 2026-12-11T08:07:47Z `attempt`: Split explicit clearing, global correction clearing and confirmed feature reset. Added SQL reopen, watermark and TasteRank epoch checks. Focused tests and APK build are running. (partial)
- 2026-12-11T08:11:55Z `attempt`: Final Gradle run passed three focused SQL-backed tests and assembleDebug. Covered each polarity, explicit and combined clears, title/global watermark reconstruction while recording is paused, SQL reopen and real TasteRank cache epoch. (worked)
- 2026-12-11T08:11:57Z `fix`: Global inference clear preserves all explicit feature polarities and title-specific rejections. Three focused SQL regressions verify rebuild, paused recording, DB reopen and TasteRank invalidation.
