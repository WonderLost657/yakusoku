# V6E · Capacity and failure behavior

The existing asyncpg QueuePool allows 10 retained connections and 5
overflow per worker, pre-ping, 1800 s recycle and 30 s checkout timeout.
At 50 distinct clients both optimized runs reached 15 concurrent checkouts
and ended with 10 idle and zero borrowed. Mean acquisition was 261 and
331 ms. Python consumed 98% and 96% of one core including the synthetic
client. Increasing workers would multiply connection demand. No hosted
quota evidence supports a larger pool. Budget replicas × workers ×
(size + overflow) plus migrations, background work and operator reserve.

One tight stream behaved differently. At ten simultaneous retries against
one owner, mean advisory call time was 133 and 679 ms. This includes
scheduling and driver overhead. The slower run spent little CPU and P95
rose to 2711 ms. No proof of starvation freedom. A hot owner can occupy
multiple connections. Preserve database serialization and monitor queue
time separately from lock waits. No new queue or automatic retry.

A real one-slot pool with 100 ms checkout reproduced an uncaught timeout.
The shared DB dependency now rolls back and maps SQLAlchemy pool timeout
to a generic 503. Legacy journal credential verification propagates that
timeout instead of reporting a bad token. No default change. Android's
30 s call budget can expire before the default server pool timeout.
A separate 50 ms transaction-local statement timeout, terminated backend
connection and cancelled sleep all allowed subsequent reads. No global
statement deadline or worker limit added. Tune on a clone with real
resource budgets before release.

Process peak RSS barely changed (130504/130432 versus 128672/128568 KiB).
For a separate allocation probe, warm one call, collect garbage, start
tracemalloc, run 20 sequential identical calls against fixture owner 200,
collect and read current/peak bytes. Duplicate push peak fell from 3697860
to 2841102, retained 15969 to 12177. First-page peak rose from 1797315
to 1878587, retained 28500 to 69696. Includes ASGI client buffers,
excludes native and PostgreSQL memory. Short probes cannot establish
long-term leak freedom. [All workload metrics](V6_METRICS.csv).
