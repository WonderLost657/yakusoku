# #0038 Advanced personalization resets inferred profile immediately without confirmation

- 2026-12-11T07:30:32Z `issue`: Advanced personalization resets inferred profile immediately without confirmation [app/src/main/java/eu/kanade/presentation/more/PersonalizationSettingsScreen.kt]
- 2026-12-11T07:30:44Z `attempt`: Added confirmation before inferred-profile reset from advanced personalization. [app/src/main/java/eu/kanade/presentation/more/PersonalizationSettingsScreen.kt] (partial)
- 2026-12-11T07:41:42Z `fix`: Native advanced-settings check shows a confirmation dialog before reset; cancel leaves the profile untouched. [app/src/main/java/eu/kanade/presentation/more/PersonalizationSettingsScreen.kt]
