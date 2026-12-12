# #0055 Stream selector promises remembered playback even when remembrance is disabled or loading fails

- 2026-12-12T00:06:57Z `issue`: Stream selector promises remembered playback even when remembrance is disabled or loading fails [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/components/dialogs/StreamSelectorDialog.kt]
- 2026-12-12T00:23:23Z `fix`: Show remembrance copy only when enabled, and describe successful loading. Compose tests verify highlight versus confirmation and disabled preference copy.
