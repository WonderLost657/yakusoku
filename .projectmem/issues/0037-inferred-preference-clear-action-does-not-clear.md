# #0037 Inferred preference Clear action does not clear confirmation or rejection watermarks

- 2026-12-11T07:25:45Z `issue`: Inferred preference Clear action does not clear confirmation or rejection watermarks [app/src/main/java/eu/kanade/presentation/more/PersonalizationSettingsScreen.kt:985]
- 2026-12-11T07:29:46Z `attempt`: Clear now removes feature-specific confirmation, polarity and rejection watermark, and deactivates global rejection records while retaining title-specific feedback; integration test added. [app/src/main/java/eu/kanade/tachiyomi/data/tastefusion/TasteFusionPipeline.kt] (partial)
- 2026-12-11T07:34:17Z `attempt`: Integration test failed: rejection watermark remains after clear despite deactivating global correction. [app/src/test/java/eu/kanade/tachiyomi/data/tastefusion/TasteFusionIntegrationAndBenchmarkTest.kt:283] (failed)
- 2026-12-11T07:35:55Z `fix`: Global inferred correction clear passes integration checks for rejection, confirmation and polarity, preserving separate title feedback. [app/src/main/java/eu/kanade/tachiyomi/data/tastefusion/TasteFusionPipeline.kt]
