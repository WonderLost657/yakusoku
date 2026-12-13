# #0065 Personalization segmented preferences lack selected accessibility semantics and can fall below 48 dp

- 2026-12-13T05:31:22Z `issue`: Personalization segmented preferences lack selected accessibility semantics and can fall below 48 dp [app/src/main/java/eu/kanade/presentation/more/PersonalizationSettingsScreen.kt:1383]
- 2026-12-13T05:31:42Z `attempt`: Preference segments now expose selected radio semantics and have 48 dp minimum height; verification pending. (partial)
- 2026-12-13T10:18:05Z `fix`: Verified PersonalizationSegmentsTest (4/4) with 48 dp targets and radio selection semantics.
