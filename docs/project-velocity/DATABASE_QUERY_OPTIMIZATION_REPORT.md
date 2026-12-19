# V5B · SQLDelight storage

[Audit](V5_DATA_PROCESSING_AUDIT.md) and [measurements](V5_PERFORMANCE_COMPARISON.md).

YtieEventRepositoryImpl.getStorageStats now maps a single storageSnapshot statement. One SQLite read snapshot covers five counts, nullable oldest and newest event times and the original payload estimate. This removes six statement executions and avoids mixing commits between counts. Preserve SQLite length semantics and Kotlin Long weights 240/320/320/192. Empty payload sum stays zero. Counting includes imports.

EXPLAIN still shows a payload scan. Scalar minimum and maximum search ytie_events_occurred_at_idx. SQLite can count via an existing index without fetching payloads. No extra index, schema, storage, write amplification, migration or durability setting. The [history](STATISTICS_AND_HISTORY_OPTIMIZATION.md) and [event](EVENT_BATCH_PROCESSING_CONTRACT.md) changes reuse existing keys. No change to journal transactions or deletion checkpoints.
