# V6B · PostgreSQL

In SyncService.push_changes, prefetch each owner's distinct Library keys
and exact anime/episode pairs in groups of 200. Refresh existing ORM state
after taking the stream lock. Keep new objects in the lookup so repeated
keys see preceding edits with autoflush disabled. Process in request order.
One existing commit. No changes to version allocation, device idempotency,
timestamp comparisons, preferences, isolation or durability. For 200+200
fresh records, driver calls fell from 407 to 9. The boundary test uses
201+201 keys and a repeat, requiring four record reads.

On PostgreSQL 16.16 during the first load, ANALYZE followed by EXPLAIN
(ANALYZE, BUFFERS) on account_sync_records for one owner and 200 existing
episode keys showed a BitmapAnd/BitmapOr plan with 38.895 ms planning
and 13.785 ms execution. Grouping keys by entity used the primary index
with 5.600 ms planning and 2.669 ms execution. Single illustrative samples
during growth, not steady-state estimates. Reproduce in yakusoku_auth
with SELECT * WHERE owner_id equals the scalar id lookup for fixture
subject '200'. Compare (entity,key) IN tuples against entity='episode_progress'
AND key IN a literal list of episode:000000 through episode:000199.
Use the same owner for changes, revision > 10000, category='progress',
ORDER BY revision LIMIT 201. Primary index served 201 rows in 0.252 ms.
V1 exercised the category index too. Both support owner-first retrieval.

After the last run the changes primary index occupied 3328 KiB and
owner/category/revision 3600 KiB. No evidence to pay for another index
on every write, change uniqueness, rebuild tables or lock deployed data.
Alembic 0001–0003 unchanged. Fresh upgrade and repeat upgrade tests
verify private objects and identify missing externally managed public
tables. Legacy tests use isolated metadata-created tables. Never use
create_all as production migration. No Android schema change or #0108 reopening.
