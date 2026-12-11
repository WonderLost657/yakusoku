# #0051 Player episode drawer omits watched and partial playback status and uses 32 dp bookmark controls

- 2026-12-11T23:45:54Z `issue`: Player episode drawer omits watched and partial playback status and uses 32 dp bookmark controls [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/components/dialogs/EpisodeListDialog.kt:162]
- 2026-12-11T23:46:37Z `attempt`: Show stored watched or elapsed state, use champagne current indicator and enlarge drawer action targets; compile and native verification pending. (partial)
- 2026-12-11T23:55:01Z `attempt`: Focused Compose regression verifies watched and partial elapsed labels; drawer controls and real playback still require native checks. (partial)
