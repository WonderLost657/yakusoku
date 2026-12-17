# Velocity V2

Started on clean main at 15ba8e114. The numbered V2A–G checkpoints in the request split the V1 roadmap differently and put storage first.

## V2A · Manga database

Reproduced #0108 on both memo columns. Migration 33 stored UTF-8 JSON bytes when omitted. Fresh 34 stored text. SQLite preserved the same JSON but typeof and equality against a byte binding differed. The adapter expects bytes. Normal inserts bind encoded JsonObject, updates retain the current value on null. Empty JSON is {}, not zero bytes. Explicit SQL NULL violates NOT NULL.

SQLDelight rejected a direct hex literal in .sq. Fresh schema 35 and migration 34 use CAST to BLOB. Neither editing migration 33 nor changing fresh DDL alone would repair both deployed layouts. SQLite has no ALTER DEFAULT. The open helper transaction stages dependent rows before dropping the two parents, restores explicit identities and values without firing version updates and reinstates indexes and triggers. Staged text becomes bytes before triggers can fire. Existing BLOB values stay unchanged. No sqlite_master writes or FK disabling in the migration. Budget temporary space for the copies and journal. Test large libraries and interrupted upgrades on hardware before release.

SQLDelight expands wildcards using migration history. A first draft referenced a category timestamp absent from clean 34. The final migration joins a one-row default on the sole potentially shared column, preserving historical timestamps and supplying zero only on the older clean layout. It rebuilds that relation with the migration 26 trigger and canonicalizes the favorite trigger name. This removes all previous manga parity exceptions. Anime DDL is unchanged.

Run `python3 docs/design/cinematic-noir-evolution/check_upgrades.py` with Git history. Covers earliest available manga schema 24 through 35, clean 34 through 35, anime 139 through 148, row comparisons, integrity, foreign keys, view preparation, schema objects and defaults. The generated Android driver fixture and backup model round trip are separate checks. No user database was opened.
