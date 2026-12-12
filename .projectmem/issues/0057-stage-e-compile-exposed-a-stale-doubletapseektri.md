# #0057 Stage E compile exposed a stale DoubleTapSeekTriangles import after replacing animated gesture feedback

- 2026-12-12T00:14:14Z `issue`: Stage E compile exposed a stale DoubleTapSeekTriangles import after replacing animated gesture feedback [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/GestureHandler.kt]
- 2026-12-12T00:22:05Z `fix`: Removed the orphaned animation import. The subsequent Stage E compile succeeded and Compose tests ran.
