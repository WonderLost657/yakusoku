# #0129 ChapterLoader leaves failed loaders assigned, then retry replaces them without recycling HTTP scope or archive. Cancellation can publish Error.

- 2026-12-19T03:51:56Z `issue`: ChapterLoader leaves failed loaders assigned, then retry replaces them without recycling HTTP scope or archive. Cancellation can publish Error. [app/src/main/java/eu/kanade/tachiyomi/ui/reader/loader/ChapterLoader.kt:66]
- 2026-12-19T07:16:45Z `fix`: V8D MangaReaderStageM3Test passed failure recycling, replacement and cancellation cleanup. Follow-up #0130 covers concurrent retry.
