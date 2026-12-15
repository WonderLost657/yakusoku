# #0092 Reading consent keys used literal app_state_ rather than Preference.appStateKey. Verify backup exclusion.

- 2026-12-15T00:02:48Z `issue`: Reading consent keys used literal app_state_ rather than Preference.appStateKey. Verify backup exclusion.
- 2026-12-15T00:03:03Z `attempt`: Both opt-ins now use Preference.appStateKey, filtered by PreferenceBackupCreator and PreferenceRestorer. (worked)
- 2026-12-15T00:06:11Z `fix`: readingConsentIsolationAndReopen passed both Preference.isAppState checks and reopen after opt-in, correction and delete.
