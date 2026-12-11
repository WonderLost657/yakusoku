# #0033 Source selection confirmation remains visible after switching sources

- 2026-12-11T06:43:45Z `issue`: Source selection confirmation remains visible after switching sources [app/src/main/java/eu/kanade/presentation/entries/anime/AnimeScreen.kt:1419]
- 2026-12-11T06:45:37Z `attempt`: Reset matching on success, guard callbacks by operation, and serialize source memo writes; verification pending [app/src/main/java/eu/kanade/tachiyomi/ui/entries/anime/AnimeScreenModel.kt] (partial)
- 2026-12-11T06:46:39Z `attempt`: First Gradle run failed: coroutineContext unresolved in suspend helper; correcting import and retrying [app/src/main/java/eu/kanade/tachiyomi/ui/entries/anime/AnimeScreenModel.kt:545] (failed)
- 2026-12-11T06:54:58Z `attempt`: Focused source and Anime Details tests passed; serialized remote writes with source memo updates for overlap safety, final rerun pending [app/src/main/java/eu/kanade/tachiyomi/ui/entries/anime/AnimeScreenModel.kt] (partial)
- 2026-12-11T07:00:34Z `fix`: Successful source loads return to Idle; operation guards and serialized memo/episode updates passed source and Anime Details regression tests [app/src/main/java/eu/kanade/tachiyomi/ui/entries/anime/AnimeScreenModel.kt]
