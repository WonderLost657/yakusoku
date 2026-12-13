# #0061 YTIE application session recovery regression failed on repeated Stage E run after earlier passes

- 2026-12-12T00:35:03Z `issue`: YTIE application session recovery regression failed on repeated Stage E run after earlier passes [app/src/test/java/eu/kanade/tachiyomi/data/ytie/YtieEngineAndStorageTest.kt]
- 2026-12-12T05:02:31Z `attempt`: The YTIE recovery test passed on the final rerun after one earlier timing failure. No YTIE code was changed. (partial)
- 2026-12-13T16:33:27Z `attempt`: Return the existing foreground Job and join both launches in the two recovery tests. Five repeated runs each passed under load. (worked)
- 2026-12-13T16:33:37Z `fix`: The test had no ordering between delayed reads and a separate startup coroutine. Job.join establishes completion before flush and assertions. 5/5 app and 5/5 playback recovery checks passed.
