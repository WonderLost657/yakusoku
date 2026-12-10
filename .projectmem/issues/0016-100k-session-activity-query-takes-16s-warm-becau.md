# #0016 100k session activity query takes 16s warm because each minute-group page sorts the remaining history

- 2026-12-10T15:27:24Z `issue`: 100k session activity query takes 16s warm because each minute-group page sorts the remaining history [data/src/main/sqldelightanime/dataanime/viewing_intelligence.sq:23]
- 2026-12-10T15:28:13Z `attempt`: Replaced repeated minute-group sorting with indexed keyset pages of projected timestamps and session IDs (partial)
- 2026-12-10T15:30:32Z `fix`: Production SQL benchmark at 100,000 sessions improved warm chart preparation from 16,015.94 ms to 352.67 ms with indexed keyset paging [data/src/main/sqldelightanime/dataanime/viewing_intelligence.sq:23]
