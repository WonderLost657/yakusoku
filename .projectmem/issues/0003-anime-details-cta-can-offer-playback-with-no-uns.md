# #0003 Anime Details CTA can offer playback with no unseen episode, and tablet label can name a different episode than playback.

- 2026-12-04T23:36:56Z `issue`: Anime Details CTA can offer playback with no unseen episode, and tablet label can name a different episode than playback. [app/src/main/java/eu/kanade/presentation/entries/anime/AnimeScreen.kt]
- 2026-12-04T23:37:27Z `attempt`: Use the same getNextUnseen result for compact and expanded CTA labels and visibility as the existing playback action. Compile pending. (partial)
- 2026-12-04T23:40:26Z `fix`: Anime Details hero and deferred CTA use the same eligible episode as playback for both layouts. compileDebugKotlin and AnimeDetailsTabRegressionTest passed.
