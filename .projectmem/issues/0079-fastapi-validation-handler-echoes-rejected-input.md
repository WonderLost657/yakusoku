# #0079 FastAPI validation handler echoes rejected input and raw validator context, including private fields.

- 2026-12-13T16:26:05Z `issue`: FastAPI validation handler echoes rejected input and raw validator context, including private fields.
- 2026-12-13T16:31:15Z `attempt`: Allowlist validation fields loc, msg and type. Test invalid registration body for private input. (worked)
- 2026-12-13T16:31:22Z `fix`: test_validation_does_not_echo_private_input passed in full 140-test backend run.
