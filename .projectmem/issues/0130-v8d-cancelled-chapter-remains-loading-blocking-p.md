# #0130 V8D cancelled chapter remains Loading, blocking preload. Overlapping loads can recycle each other before completion.

- 2026-12-19T07:15:36Z `issue`: V8D cancelled chapter remains Loading, blocking preload. Overlapping loads can recycle each other before completion. [app/src/main/java/eu/kanade/tachiyomi/ui/reader/loader/ChapterLoader.kt:45]
- 2026-12-19T07:16:29Z `attempt`: Serialize chapter loads per chapter. Publish only completed loaders, reset cancellation to Wait and race 32 retries. Verification running. (partial)
- 2026-12-19T07:27:17Z `fix`: MangaReaderStageM3Test passed cancellation to Wait and 32 concurrent same-chapter retries sharing one successful loader at f216b94bf.
