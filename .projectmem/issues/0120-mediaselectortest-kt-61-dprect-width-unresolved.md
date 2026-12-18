# #0120 MediaSelectorTest.kt:61 DpRect.width unresolved during V4 layout check. Use right minus left.

- 2026-12-18T12:49:21Z `issue`: MediaSelectorTest.kt:61 DpRect.width unresolved during V4 layout check. Use right minus left. [app/src/test/java/eu/kanade/tachiyomi/ui/home/MediaSelectorTest.kt:61]
- 2026-12-18T12:49:33Z `attempt`: Use DpRect edge differences to measure equal-width radio targets. (partial)
- 2026-12-18T12:56:05Z `fix`: DpRect edge measurements compiled. All four selector tests passed including centered bounds, 200% fonts, reversal and reduced motion.
