# #0043 Shared component tests import unavailable Compose assertion helpers

- 2026-12-11T21:13:53Z `issue`: Shared component tests import unavailable Compose assertion helpers [app/src/test/java/eu/kanade/presentation/theme/CinematicSharedComponentsTest.kt:9]
- 2026-12-11T21:14:02Z `attempt`: First focused compile failed because extensions were imported individually from the wrong package [app/src/test/java/eu/kanade/presentation/theme/CinematicSharedComponentsTest.kt] (failed)
- 2026-12-11T21:14:55Z `attempt`: Test imports compile; Robolectric UI execution now fails before assertions in idling strategy [app/src/test/java/eu/kanade/presentation/theme/CinematicSharedComponentsTest.kt] (partial)
- 2026-12-11T21:15:04Z `attempt`: Robolectric test setup omitted SDK configuration, leaving Build.FINGERPRINT null [app/src/test/java/eu/kanade/presentation/theme/CinematicSharedComponentsTest.kt] (partial)
- 2026-12-11T21:16:07Z `attempt`: Adding Robolectric SDK configuration removes fingerprint NPE; Compose UI test now fails with UnsatisfiedLinkError [app/src/test/java/eu/kanade/presentation/theme/CinematicSharedComponentsTest.kt] (partial)
- 2026-12-11T21:16:13Z `attempt`: Compose Robolectric test reaches app setup but Conscrypt native library is unavailable on this host [app/src/test/java/eu/kanade/presentation/theme/CinematicSharedComponentsTest.kt] (partial)
- 2026-12-11T21:17:06Z `attempt`: Configured Robolectric SDK and disabled host Conscrypt JNI; shared-component UI semantics test and token tests pass [app/src/test/java/eu/kanade/presentation/theme/CinematicSharedComponentsTest.kt] (worked)
- 2026-12-11T21:17:09Z `fix`: Shared component tests run under Robolectric SDK with Conscrypt native mode off; target and state checks pass [app/src/test/java/eu/kanade/presentation/theme/CinematicSharedComponentsTest.kt]
- 2026-12-11T21:19:23Z `fix`: Shared component Robolectric test setup fixed; token and component semantics tests pass on latest Kotlin sources [app/src/test/java/eu/kanade/presentation/theme/CinematicSharedComponentsTest.kt]
