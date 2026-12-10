# #0022 Installation-wide databases and preferences expose prior account data after account switches

- 2026-12-10T20:47:11Z `issue`: Installation-wide databases and preferences expose prior account data after account switches [app/src/main/java/eu/kanade/tachiyomi/di/AppModule.kt:88]
- 2026-12-10T20:49:33Z `attempt`: Added durable profile-slot registry and synthetic transition tests; integration and verification remain. (partial)
- 2026-12-10T20:51:20Z `attempt`: Bound SQLDelight and profile preferences to frozen local slot; auth metadata and encrypted token store remain device-scoped. UI/auth transitions are not wired. (partial)
- 2026-12-10T21:02:41Z `attempt`: Added process-frozen scoped storage, auth transition barrier, profile choice, and feedback scope gates; Android compilation and full lifecycle verification remain. (partial)
