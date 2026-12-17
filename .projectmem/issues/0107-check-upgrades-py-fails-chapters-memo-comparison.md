# #0107 check_upgrades.py fails chapters.memo comparison against schema 34. Inspect historical migration range in diagnostic.

- 2026-12-17T20:35:00Z `issue`: check_upgrades.py fails chapters.memo comparison against schema 34. Inspect historical migration range in diagnostic. [docs/design/cinematic-noir-evolution/check_upgrades.py:58]
- 2026-12-17T20:35:29Z `attempt`: In-memory diagnostic through 33.sqm preserves rows and exposes differing memo defaults in chapters and mangas. Keep strict parity assertion. (partial)
- 2026-12-17T20:35:54Z `attempt`: Extended check_upgrades.py to range(24, 34). Manga 34 integrity and backup checks pass. Final strict comparison now exposes #0108. (worked)
- 2026-12-17T20:36:00Z `fix`: Harness now runs 33.sqm and prints manga 34 OK before separate strict default mismatch #0108. No exclusions added.
