# V6F · Native acceleration

Keep FastAPI, Pydantic, SQLAlchemy and asyncpg. On the first 200-event profile,
validation took 8.87 ms and canonical fingerprint preparation took 8.09 ms.
Even removing both entirely would save under 9% of the first baseline
197.59 ms median fresh push. These isolated loop medians do not predict
tail latency. Pydantic already uses native code. The digest includes Python
JSON number formatting, escaped Unicode and sorted keys persisted as the
operation identity. Changing it risks rejecting historic retries.

Replay is shorter and more CPU sensitive. Removing record reads and the
second response traversal addresses avoidable work without another ABI.
No equivalent conversion-inclusive candidate demonstrated the required
20% end-to-end gain. No PyO3 build, native timings, Android dependency,
auth change or model activation. Revisit only with repeatable residual
profiles on the target runtime and byte-identical historical digests.
See [measurements](V6_PERFORMANCE_COMPARISON.md).
