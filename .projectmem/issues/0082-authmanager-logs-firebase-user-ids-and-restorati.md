# #0082 AuthManager logs Firebase user IDs and restoration error messages. Remove identity details from diagnostics.

- 2026-12-13T16:41:14Z `issue`: AuthManager logs Firebase user IDs and restoration error messages. Remove identity details from diagnostics.
- 2026-12-13T17:06:03Z `attempt`: Remove identity values and raw exception messages from AuthManager and FirebaseAuthService logs. (worked)
- 2026-12-13T17:06:15Z `fix`: Reviewed redacted Firebase log calls and passed both authentication test classes.
