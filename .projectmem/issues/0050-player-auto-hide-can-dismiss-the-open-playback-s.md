# #0050 Player auto-hide can dismiss the open playback settings menu during interaction

- 2026-12-11T23:42:10Z `issue`: Player auto-hide can dismiss the open playback settings menu during interaction [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/TopRightPlayerControls.kt:98]
- 2026-12-11T23:42:31Z `attempt`: Pause player auto-hide while playback settings menu is expanded; clear on hide or lock. Verification pending. (partial)
- 2026-12-11T23:55:03Z `attempt`: Compose test verifies menu open and selection-close callbacks; actual overlay timeout requires native playback verification. (partial)
