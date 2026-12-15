# #0094 MangaRestorationTest.mangaRoutesStayOutsidePlaybackAndYtie fails at line 108 with reading observer wiring. Preserve original isolation assertion.

- 2026-12-15T00:07:39Z `issue`: MangaRestorationTest.mangaRoutesStayOutsidePlaybackAndYtie fails at line 108 with reading observer wiring. Preserve original isolation assertion.
- 2026-12-15T00:34:08Z `attempt`: Moved ReadingStore from data.ytie to data.reading and updated reader, manga UI and DI imports so no reader or manga path references YTIE. (worked)
- 2026-12-15T00:34:08Z `fix`: MangaRestorationTest.mangaRoutesStayOutsidePlaybackAndYtie PASSED unchanged at line 108; the isolation assertion still forbids ytie, AdaptiveSourceSelector and PlayerActivity under ui/reader, ui/entries/manga and home/MangaTabs.kt.
