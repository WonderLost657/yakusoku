# #0113 V3 synthetic JSON fixture reader passed parse_float strings directly to struct.pack. Check binary32 conversion against Kotlin.

- 2026-12-18T07:15:12Z `issue`: V3 synthetic JSON fixture reader passed parse_float strings directly to struct.pack. Check binary32 conversion against Kotlin.
- 2026-12-18T07:15:24Z `attempt`: Converted JSON numeric tokens to float before binary32 packing. Parsed all 17 scenarios. (worked)
- 2026-12-18T07:15:29Z `fix`: Synthetic reader now decodes all 17 cases, including 5,000 rows and nonzero conditional contributions.
