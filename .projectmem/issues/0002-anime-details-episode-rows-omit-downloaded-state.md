# #0002 Anime Details episode rows omit downloaded state and download controls

- 2026-12-04T23:23:04Z `issue`: Anime Details episode rows omit downloaded state and download controls [app/src/main/java/eu/kanade/presentation/entries/anime/AnimeScreen.kt]
- 2026-12-04T23:23:29Z `attempt`: Show existing downloaded state in episode rows; download enqueue controls remain absent. (partial)
- 2026-12-05T02:10:05Z `fix`: The user changed the scope to streaming-only. Episode rows now present watched state and progress, and the checklist excludes download controls.
