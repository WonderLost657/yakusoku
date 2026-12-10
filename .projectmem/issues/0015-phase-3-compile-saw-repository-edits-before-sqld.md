# #0015 Phase 3 compile saw repository edits before SQLDelight and domain artifacts were regenerated

- 2026-12-10T15:26:44Z `issue`: Phase 3 compile saw repository edits before SQLDelight and domain artifacts were regenerated [data/src/main/java/tachiyomi/data/contentsense/ContentSenseRepositoryImpl.kt:211]
- 2026-12-10T15:41:59Z `attempt`: Stopped superseded runs and started a single build after all Kotlin and SQL sources were staged (partial)
- 2026-12-10T15:43:41Z `fix`: Single Gradle run regenerated SQLDelight and compiled the final app Kotlin sources, including the new screen and repository methods [app/src/main/java/eu/kanade/tachiyomi/ui/stats/ViewingIntelligenceContent.kt]
