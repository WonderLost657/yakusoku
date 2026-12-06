# #0006 SettingsNavigationTest section inventory assertion fails during overhaul regression run.

- 2026-12-04T23:50:33Z `issue`: SettingsNavigationTest section inventory assertion fails during overhaul regression run. [app/src/test/java/eu/kanade/presentation/more/settings/screen/account/SettingsNavigationTest.kt]
- 2026-12-04T23:52:02Z `attempt`: The baseline already shows Data and storage. Reorganized Settings into Viewing and App, with explicit Backup and restore label. Final regression pending. (partial)
- 2026-12-05T02:55:04Z `fix`: The Settings menu uses a scrollable column for its short destination list. All nine SettingsNavigationTest cases and the focused Account UI retest passed.
