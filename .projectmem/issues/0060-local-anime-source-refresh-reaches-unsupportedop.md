# #0060 Local Anime Source refresh reaches UnsupportedOperationException during native Details playback fixture

- 2026-12-12T00:33:13Z `issue`: Local Anime Source refresh reaches UnsupportedOperationException during native Details playback fixture [app/src/main/java/eu/kanade/tachiyomi/ui/entries/anime/AnimeScreenModel.kt]
- 2026-12-12T00:34:31Z `attempt`: Connected the separate details, episode and season API methods to LocalAnimeSource's existing file readers. The native failure originated in the interface defaults. (partial)
