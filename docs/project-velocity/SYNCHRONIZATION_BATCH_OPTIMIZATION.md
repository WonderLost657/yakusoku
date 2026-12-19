# V6C · Batch and restore contract

After the locked owner operation lookup, only unknown IDs need records,
dependent timelines, parent sessions and erase fences. Group keys inside
the authenticated owner predicate by entity. Still validate every mutation,
compare every digest, retain response order and process new operations
sequentially. A repeated ID with changed content still aborts with 409.
Mixed batches retain in-memory operations. Duplicate applied operations
return duplicate. Other recorded decisions retain their original status.
New writes commit before success. Retries cannot substitute arrival time
for event time or bypass generation and base revision checks.

Schema 1 still permits 1–200 mutations and 1 MiB per push. Empty sync is
a pull with no changes. Fetch at most 201 rows for 200 results, using
the extra row only for hasMore. Empty pages retain their cursor. Cursor
numbers are positions within the authenticated stream, never authority
to read a different stream. A future cursor is not proof of completion.

Android AccountSyncCoordinator drains erase work, uses policy checks,
acknowledges the durable outbox and applies pages through AccountSyncStore.
The store commits application and cursor together. The transport limits
downloads to 20 MiB and calls to 30 seconds. HTTP 408, 429, 5xx and I/O
failures request retry. 401/403 and incompatible responses remain separate.
No eager restore, client changes, local batching changes or new sync scope.
See [integrity tests](V6_SECURITY_AND_SYNC_INTEGRITY_REPORT.md).
