# #0109 MangaLibraryUpdateJob per-title catch(Throwable) includes cancellation in ordinary update failures. Test cancellation before notification or persistence.

- 2026-12-17T20:36:29Z `issue`: MangaLibraryUpdateJob per-title catch(Throwable) includes cancellation in ordinary update failures. Test cancellation before notification or persistence. [app/src/main/java/eu/kanade/tachiyomi/data/library/manga/MangaLibraryUpdateJob.kt:299]
- 2026-12-19T03:53:46Z `attempt`: Guard four title/metadata workers and outer result mapping against cancellation, including stopped transports. Host verification pending. (partial)
- 2026-12-19T07:16:39Z `fix`: UpdateFailureTest passed 100 cancelled-child and active IO controls in V8D. Four worker paths propagate cancellation. Device notifications pending.
