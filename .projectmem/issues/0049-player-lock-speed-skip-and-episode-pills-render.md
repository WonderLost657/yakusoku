# #0049 Player lock, speed, skip and episode pills render below 48 dp touch height

- 2026-12-11T23:41:31Z `issue`: Player lock, speed, skip and episode pills render below 48 dp touch height [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/BottomLeftPlayerControls.kt:72]
- 2026-12-11T23:41:58Z `attempt`: Set 48 dp minimum height on lock, speed, skip and episode actions; compile and native verification pending. (partial)
- 2026-12-11T23:55:06Z `attempt`: Compose tests verify 48 dp skip and episodes actions; lock and speed target sizes still need native verification. (partial)
