# #0099 MediaSelectorTest frozen-clock selection assertion fails in both orientations at line 43

- 2026-12-17T13:14:35Z `issue`: MediaSelectorTest frozen-clock selection assertion fails in both orientations at line 43
- 2026-12-17T13:15:53Z `attempt`: Explicit semantics click still failed at first paused-clock selection assertion. (failed)
- 2026-12-17T13:17:15Z `attempt`: Passed selection explicitly and verified callback delivered Manga. Paused-clock semantics still stale in isolated test. (failed)
- 2026-12-17T13:18:18Z `attempt`: Use production MediaNavigator and drain pending UI events before advancing paused clock. Both orientations and six restoration tests passed. (worked)
- 2026-12-17T13:18:21Z `fix`: MediaSelectorTest now verifies production callbacks, selected semantics mid-transition and rapid reversal. 8/8 passed.
