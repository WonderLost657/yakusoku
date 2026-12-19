# #0127 V7 mixed app host suite Temurin 17.0.14+7 SIGSEGV in libjvm Node::uncast after 218 passes during RecommendationCatalogScaleTest. Investigate JIT and rerun unchanged.

- 2026-12-19T03:36:46Z `issue`: V7 mixed app host suite Temurin 17.0.14+7 SIGSEGV in libjvm Node::uncast after 218 passes during RecommendationCatalogScaleTest. Investigate JIT and rerun unchanged.
- 2026-12-19T03:37:21Z `attempt`: Temurin 17.0.14 mixed debug run aborted with SIGSEGV on C2 CompilerThread1 compiling Robolectric SQLiteStatement executeUpdateDelete. 218 printed passes, scale test interrupted. (failed)
- 2026-12-19T03:42:23Z `attempt`: OpenJDK 17.0.21 test worker reran unchanged original selection plus startup, navigation, cache and auth. 311 passed including LATENCY. Temurin C2 cause still open. (worked)
