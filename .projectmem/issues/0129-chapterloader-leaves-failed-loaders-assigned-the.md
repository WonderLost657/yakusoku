# #0129 ChapterLoader leaves failed loaders assigned, then retry replaces them without recycling HTTP scope or archive. Cancellation can publish Error.

- 2026-12-19T03:51:56Z `issue`: ChapterLoader leaves failed loaders assigned, then retry replaces them without recycling HTTP scope or archive. Cancellation can publish Error. [app/src/main/java/eu/kanade/tachiyomi/ui/reader/loader/ChapterLoader.kt:66]
- 2026-12-19T04:09:20Z `attempt`: Recycle failed, replaced and stale loaders; keep cancellation out of State.Error. Host regression passed; native reader teardown remains a device gate. (worked)
- 2026-12-19T04:09:20Z `fix`: MangaReaderStageM3Test chapterLoaderRecyclesFailedAndReplacedLoadersAndKeepsCancellationOutOfErrorState passed.
