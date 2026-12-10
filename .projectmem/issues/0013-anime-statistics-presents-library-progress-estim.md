# #0013 Anime statistics presents library progress estimate as watched duration and formats seconds as milliseconds

- 2026-12-10T15:01:33Z `issue`: Anime statistics presents library progress estimate as watched duration and formats seconds as milliseconds [app/src/main/java/eu/kanade/presentation/more/stats/AnimeStatsScreenContent.kt:127]
- 2026-12-10T15:01:49Z `attempt`: Label library progress as estimate and interpret stored episode positions in seconds (partial)
- 2026-12-10T15:02:18Z `attempt`: Restored milliseconds: PlayerViewModel stores seconds multiplied by 1000; retained estimate label (partial)
- 2026-12-10T15:02:58Z `fix`: Clarified library progress estimate; unit was already milliseconds, as confirmed by PlayerViewModel; app compile passed [app/src/main/java/eu/kanade/presentation/more/stats/AnimeStatsScreenContent.kt]
