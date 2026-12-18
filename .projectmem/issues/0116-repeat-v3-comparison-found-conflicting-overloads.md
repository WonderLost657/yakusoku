# #0116 Repeat V3 comparison found conflicting overloads from incremental Kotlin test classes after temporary source roots changed. Isolate generated tests and invalidate previous outputs.

- 2026-12-18T07:33:53Z `issue`: Repeat V3 comparison found conflicting overloads from incremental Kotlin test classes after temporary source roots changed. Isolate generated tests and invalidate previous outputs.
- 2026-12-18T07:35:02Z `attempt`: Running :domain:cleanCompileDebugUnitTestKotlin before temporary replay removed duplicate overloads. Domain test compiler passed. (worked)
- 2026-12-18T07:35:07Z `fix`: Comparison driver cleans only domain Kotlin test compilation before injecting the historical and host variants. Repeat compilation succeeded.
