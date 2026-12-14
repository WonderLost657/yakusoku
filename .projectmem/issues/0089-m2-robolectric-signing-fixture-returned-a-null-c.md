# #0089 M2 Robolectric signing fixture returned a null current signer. Four package tests failed.

- 2026-12-14T08:00:00Z `issue`: M2 Robolectric signing fixture returned a null current signer. Four package tests failed.
- 2026-12-14T08:00:38Z `attempt`: Configured Robolectric ShadowSigningInfo.setSignatures, leaving production certificate validation unchanged. Added registered source lifecycle assertions. (partial)
- 2026-12-14T08:03:02Z `attempt`: Six tests passed after fixing Robolectric certificate state. Discovery now sees untrusted package, but PathClassLoader registration timed out on the host JVM. (partial)
- 2026-12-14T08:03:42Z `attempt`: Inject JVM fixture classloader only in test after trust gate. Production resolves classes from installed APK with identity and type checks. Native DEX gate remains. (partial)
