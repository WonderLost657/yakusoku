# #0102 PlayerActivity.copyFontsDirectory leaves stream pairs without use and writes MPV properties from an unowned IO scope. Verify FD growth and late callbacks before release.

- 2026-12-17T14:06:30Z `issue`: PlayerActivity.copyFontsDirectory leaves stream pairs without use and writes MPV properties from an unowned IO scope. Verify FD growth and late callbacks before release. [app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerActivity.kt:574]
- 2026-12-19T04:09:20Z `attempt`: Close all copy stream pairs through PlayerFileCopy and bind font/button work to lifecycleScope with post-exit MPV guards. Host tests passed; device descriptor growth and late-callback checks remain. (partial)
