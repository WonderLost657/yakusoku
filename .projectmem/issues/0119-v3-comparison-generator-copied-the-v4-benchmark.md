# #0119 V3 comparison generator copied the V4 benchmark into ComparisonTest.kt and produced conflicting declarations at lines 31 and 37.

- 2026-12-18T12:43:25Z `issue`: V3 comparison generator copied the V4 benchmark into ComparisonTest.kt and produced conflicting declarations at lines 31 and 37. [ytie/compare.py:68]
- 2026-12-18T12:43:38Z `attempt`: Moved the unified probe after localCompute so the V3 source generator only splices the original benchmark. (partial)
- 2026-12-18T12:48:10Z `fix`: V3 isolated comparison compiled and passed all eight tests including replay, residual checks and five JVM forks.
