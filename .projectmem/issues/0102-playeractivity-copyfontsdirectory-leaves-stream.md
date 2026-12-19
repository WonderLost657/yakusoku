# #0102 PlayerActivity.copyFontsDirectory leaves stream pairs without use and writes MPV properties from an unowned IO scope. Verify FD growth and late callbacks before release.

- 2026-12-17T14:06:30Z `issue`: PlayerActivity.copyFontsDirectory leaves stream pairs without use and writes MPV properties from an unowned IO scope. Verify FD growth and late callbacks before release. [app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerActivity.kt:574]
- 2026-12-19T07:16:35Z `attempt`: V8D copy streams closed on success and failures in PlayerFileCopyTest. Lifecycle child now dispatches final guard and MPV calls on main. Device FD and destruction checks pending. (partial)
