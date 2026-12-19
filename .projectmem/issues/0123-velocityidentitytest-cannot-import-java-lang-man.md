# #0123 VelocityIdentityTest cannot import java.lang.management on Android test compile classpath. Use existing reflective host instrumentation.

- 2026-12-19T02:16:39Z `issue`: VelocityIdentityTest cannot import java.lang.management on Android test compile classpath. Use existing reflective host instrumentation.
- 2026-12-19T02:20:37Z `attempt`: Reuse reflective ThreadMXBean probe in VelocityIdentityTest. Compile and baseline passed. (worked)
- 2026-12-19T02:20:42Z `fix`: VelocityIdentityTest passed with 104 host timing and allocation samples after removal of desktop-only imports.
