# #0131 MetadataCacheInterceptor stale lookup catches Exception and replaces cancellation with initial IOException. Restrict fallback handling to IO failures.

- 2026-12-19T07:18:40Z `issue`: MetadataCacheInterceptor stale lookup catches Exception and replaces cancellation with initial IOException. Restrict fallback handling to IO failures. [core/common/src/main/java/eu/kanade/tachiyomi/network/interceptor/MetadataCacheInterceptor.kt:82]
- 2026-12-19T07:19:36Z `attempt`: Proxy chain reproduced UnknownHostException masking cancelled cache lookup. Catch only IOException in fallback. Retest pending. (partial)
- 2026-12-19T07:30:07Z `fix`: Recompiled MetadataCacheInterceptor now propagates CancellationException in same proxy reproducer that returned UnknownHostException before. Fallback catches IOException only.
