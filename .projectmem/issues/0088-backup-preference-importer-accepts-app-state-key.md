# #0088 Backup preference importer accepts app-state keys that could restore executable manga approvals.

- 2026-12-14T07:58:09Z `issue`: Backup preference importer accepts app-state keys that could restore executable manga approvals.
- 2026-12-14T07:58:33Z `attempt`: PreferenceRestorer now excludes app-state keys, matching backup creation. Testing Android build and trust isolation. (partial)
- 2026-12-14T08:06:14Z `attempt`: Added backup regression after main compilation, so the test saw private visibility from the previous build. Rerunning all modules together. (failed)
- 2026-12-14T08:55:00Z `fix`: Verified `BackupSourceMappingTest` (2/2) together with all modules in clean Gradle build; `PreferenceRestorer` ignores `app_state_*` approval keys.
