# Yakusoku — Cinematic Noir Stitch Implementation Checklist

Authoritative design system: Stitch Project `871081121855311648`, Design System `dd216b4510d9432499bdf3e87ecef9d1` (`Cinematic Noir`).
Canvas `#090B0F` · Surface `#14171D` · Surface Elevated `#1E2024` · Divider `#24262B` · Accent `#D4B475` · On Accent `#090B0F` · Text `#F4F3EF` / `#A5A6AD` · Font `Manrope`.

Streaming-only scope: exclude episode download buttons, indicators, queues, download manager screens, filters, navigation, and download settings. Preserve streaming caches, backup/restore, MPV pipeline, and stream selector logic.

## 23 Approved Stitch Screens

| # | Screen | Group | Implementation | Screenshot Comparison | Functional Verification | Remaining Deviations | Backend Limitations |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 01 | Home (`43b7ee2652b04954b238eb7a44a63b2d`) | Group 1 | implemented | verified (`01-home.png`) | verified (unit + emulator launch) | - | - |
| 02 | Anime Details (`bfc7650717894535b7e5e9ab1b770f22`) | Group 1 | implemented | verified (`02-anime-details.png`) | verified (unit + emulator add-to-library) | - | - |
| 03 | Explore (`fe6bd3f321b54ce3945ef305998bd7e5`) | Group 1 | implemented | verified (`03-explore.png`) | verified (unit + emulator) | - | - |
| 04 | Search — Active, Suggestions & Results (`d9ce0c3905c84650b837abeb0a976ce8`) | Group 1 | implemented | verified (`04-search-active.png`, `04-search-results.png`) | verified (unit + emulator search navigation) | - | - |
| 05 | Search — Loading, Empty & Error States (`218bc2d104a64a55ad4034fe3bf5b6ff`) | Group 1 | implemented | verified (`04-search-results.png`, `05-search-states.png`) | verified (unit + emulator empty state) | - | - |
| 06 | Library (`bf2cfde6bea14fa7bc6a9cd4a0ae73a3`) | Group 2 | implemented | verified (`06-library.png`) | verified (unit + emulator populated grid) | - | Status filter mapping vs custom categories |
| 07 | Library — Selection & Bulk Management (`b85bae9fcdbf4f11874838c8805cae39`) | Group 2 | implemented | verified (`07-library-bulk.png`) | verified (unit + emulator multi-select) | - | Bulk watch-status mutation vs categories |
| 08 | Schedule (`1817fef146a64a849cfddacfb5b19d57`) | Group 2 | implemented | verified (`08-schedule.png`) | verified (unit + emulator) | - | - |
| 09 | Video Player — Controls Visible (`a0bb9eab6b5e4c82a1285d070f81e5a2`) | Group 3 | implemented | not captured (`PlaybackFixtureTest` decode timeout) | verified (unit); emulator decode timeout | Unverified live controls screenshot | Needs HW video decode or playable fixture outside headless SwiftShader |
| 10 | Video Player — Hidden, Buffering & Error (`91d6268d6aa243e4b692e179c27a614c`) | Group 3 | implemented | partial (`23-player-error-dialog.png`; buffering not captured) | verified (unit + emulator error dialog) | Buffering/idle overlay not live-captured | Needs active stream decode session |
| 11 | Video Player — Track & Settings Sheets (`7ae05b2666044f69ba11e61873cac298`) | Group 3 | implemented | not captured (`PlaybackFixtureTest` decode timeout) | verified (unit) | Unverified live sheets screenshot | Requires active player stream session |
| 12 | Pre-playback Stream Selector — Ready & Resolving (`12402f26ad3841c4800fc75238706e0c`) | Group 3 | implemented | not captured | verified (unit) | Unverified live modal screenshot | Requires multi-stream extension source |
| 13 | Pre-playback Stream Selector — Empty, Error & Retry (`e7a6093a0a5d40d68acbbc2fb0a99fa7`) | Group 3 | implemented | not captured | verified (unit) | Unverified live modal screenshot | Requires multi-stream extension source |
| 14 | Source Selection (`46d0f0875a1f49238a0e00064738da38`) | Group 3 | implemented | not captured (no secondary sources installed on emulator) | verified (unit) | Unverified live sheet screenshot | Requires >=2 compatible installed anime sources |
| 15 | You — Personal Hub (`9fc873537fbb4b8986e9a2c6daa2d15b`) | Group 4 | implemented | verified (`15-you-hub.png`) | verified (unit + emulator) | - | - |
| 16 | Taste Profile (`4648a720560e461882c5998981cdd0bc`) | Group 4 | implemented | verified (`16-taste-profile.png`) | verified (unit + emulator) | - | Boosted/muted genre & theme editors unsupported |
| 17 | Watch History (`c561a1264091440390a395c596cbcffb`) | Group 4 | implemented | verified (`17-watch-history.png`) | verified (unit + emulator) | - | - |
| 18 | Viewing Statistics (`b5b14172718c4b308a365babba024a3e`) | Group 4 | implemented | verified (`18-viewing-stats.png`) | verified (unit + emulator) | - | Weekly cadence & genre charts deferred |
| 19 | Extension Hub (`a50847112b2b42cba1b1a8d0933ea0b3`) | Group 5 | implemented | verified (`19-extension-hub.png`) | verified (unit + emulator) | - | - |
| 20 | Settings Hierarchy & Playback Preferences (`d4e38b98c8c44eabb1d7eb9a70ffd6dd`) | Group 5 | implemented | verified (`20-settings.png`, `20a-tracking-settings.png`) | verified (unit + emulator) | - | Preserves existing SettingsNavigationTest routes; dedicated playback controls live in Player settings |
| 21 | Account & Firebase Synchronization (`09e9963928fc44288dec58bb00b50001`) | Group 5 | implemented | verified (`21-account-sync.png`) | verified (unit + emulator) | - | Separate taste-profile sync toggle omitted until backend separates taste sync from library sync |
| 22 | Onboarding (`6ebbd89c7bd24e0d846e5899764d4b52`) | Group 5 | implemented | not captured (existing user state skips onboarding) | verified (unit: `YakusokuOnboardingGateTest`) | Unverified fresh-install screenshot | Requires cleared onboarding pref / fresh user install |
| 23 | Supporting Dialogs, Tracking & Feedback States (`b6e4e378d9b04c7aaf28c92860fd7124`) | Group 6 | implemented | verified (`23-confirmation.png`, `23-player-error-dialog.png`) | verified (unit + emulator dialogs) | - | - |

## Foundation & Nested Routes

- [x] Design Tokens & Typography (`CinematicTokens.kt`, `TachiyomiColorScheme.kt`, `CinematicComponents.kt`, `Manrope` fonts) | implementation: implemented | visual: verified on emulator | functional: verified (unit + emulator)
- [x] Primary Navigation & Adaptive Rail (`HomeScreen.kt`, `YakusokuBrand.kt`) | implementation: implemented | visual: verified on emulator | functional: verified (unit + emulator)
- [x] Nested Browse, Source, Migration & Extension Preference Routes | implementation: implemented | visual: partial (`19-extension-hub.png`) | functional: verified (unit)
- [x] Nested Settings Sub-screens (Appearance, Playback, Personalization, Privacy/Security, Data/Backup, About, Player Settings) | implementation: implemented | visual: partial (`20-settings.png`, `20a-tracking-settings.png`) | functional: verified (unit)
- [x] Streaming-Only Cleanup (remove remaining download UI/navigation/filters/settings & hide/remove unrelated manga/reader presentation clutter safely) | implementation: implemented | visual: verified across live tabs | functional: verified (unit)
- [x] Supporting Dialogs, Track Sheets, Snackbars & Context Menus | implementation: implemented | visual: verified (`23-confirmation.png`, `23-player-error-dialog.png`) | functional: verified (unit)

## Historical Pre-Stitch Baseline

- Prior Midnight Sakura checkpoint (`7f4db3560`): UI/presentation unit suite 657/657 passed; `PlaybackFixtureTest` passed on `Medium_Phone_API_37.0`. Now being superseded by authoritative Cinematic Noir Stitch implementation.
