# #0100 MangaExploreModelTest timeout waiting for main-thread loading state after releasing canceled request

- 2026-12-17T13:20:13Z `issue`: MangaExploreModelTest timeout waiting for main-thread loading state after releasing canceled request
- 2026-12-17T13:21:38Z `attempt`: Drained the paused Robolectric main looper while awaiting IO completion. All 11 focused P2C checks passed. (worked)
- 2026-12-17T13:21:42Z `fix`: MangaExploreModelTest idles main looper during waits and verifies 21 retained items and exactly three section requests.
