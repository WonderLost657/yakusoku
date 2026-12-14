# #0087 M2 controlled reader test cannot compile javax.imageio on Android unit test classpath.

- 2026-12-14T07:57:23Z `issue`: M2 controlled reader test cannot compile javax.imageio on Android unit test classpath.
- 2026-12-14T07:59:45Z `attempt`: Used Robolectric native graphics with Android BitmapFactory.decodeStream on the queued cached PNG. catalogueThroughReaderQueueAndDecode passed. (worked)
- 2026-12-14T07:59:49Z `fix`: MangaExtensionTest.catalogueThroughReaderQueueAndDecode passed with native Robolectric BitmapFactory, four-page preload, retry and slot isolation.
