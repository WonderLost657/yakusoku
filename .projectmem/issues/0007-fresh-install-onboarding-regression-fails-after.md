# #0007 Fresh-install onboarding regression fails after replacing the welcome layout.

- 2026-12-04T23:50:40Z `issue`: Fresh-install onboarding regression fails after replacing the welcome layout. [app/src/test/java/eu/kanade/tachiyomi/ui/more/YakusokuOnboardingGateTest.kt]
- 2026-12-04T23:52:03Z `attempt`: Update fresh-install and replay assertions to match the redesigned Yakusoku welcome title. Both routes still use the same setup state. (partial)
- 2026-12-05T01:56:16Z `fix`: Fresh and replay tests now assert the redesigned welcome title and Get started action. All 11 onboarding tests passed on 83c2d7dfd.
