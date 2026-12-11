# #0040 Your Anime Taste renders indefinite loading after an observed null profile, including after a profile reset.

- 2026-12-11T08:09:08Z `issue`: Your Anime Taste renders indefinite loading after an observed null profile, including after a profile reset. [app/src/main/java/eu/kanade/presentation/more/PersonalizationSettingsScreen.kt:682]
- 2026-12-11T08:12:00Z `fix`: Your Anime Taste now routes an observed null SQL profile to the empty state. App compilation passed. Native rendering after reset remains in the device checklist.
