# V8G catalogue latency and JVM failure

#0083 was a warm assertion failure. #0127 interrupted the test without a latency verdict. The retained fatal log identifies Temurin 17.0.14+7 C2 CompilerThread1, libjvm Node::uncast(bool) and compile 39240 of Robolectric SQLiteStatement.executeUpdateDelete. That is a host VM crash during JIT compilation. The triggering compiler condition remains unknown. Select Ubuntu OpenJDK 17.0.21.1 for the test worker as well as Gradle. Do not disable optimization or relax assertions.

RecommendationCatalogScaleTest generates deterministic rows by index, starts with 50 warmups at 100, then one cold sample, ten warmups and 30 timed calls per size. Cold here means first call at size within a warm JVM. Keep sorted indices 15 and 28 and limits cold under 1000 ms, warm median under 250 ms, P95 under 500 ms. All five sizes passed in the following runs. N=500 in milliseconds.

|Run|Cold|Median|P95|Maximum recorded JVM GC pause|
|---|---:|---:|---:|---:|
|Single method during D8|51.343|86.576|136.067|157.278|
|First mixed Gradle selection|134.409|107.389|401.158|Unrecorded|
|After assembly 1|32.320|35.536|51.266|113.637|
|After assembly 2|39.775|30.357|53.222|33.630|
|After assembly 3|36.324|36.746|57.870|51.148|
|Final mixed Gradle selection|124.657|104.833|155.270|Unrecorded|

For independent runs use the debug Gradle worker classpath, a new Java process with -ea -Xmx512m -Xlog:gc per run, construct RecommendationCatalogScaleTest and invoke its sole public method beginning LATENCY BENCHMARK by reflection. This executes its assertions outside JUnit scheduling. A separate earlier Gradle isolation attempt stopped logging during compilation and supplied no timing. Mixed runs use [normal Gradle filters](V8_REGRESSION_REPORT.md), no parallel projects, two workers, one observed test JVM. The first mixed run shared a build with packaging. During the loaded single-method run the four-CPU host showed roughly 69% CPU pressure over ten seconds. Pause maxima cover entire JVMs, not individual timing samples.

Shared process compilation history, allocations, GC and CPU competition can all change timing. The controlled fixture does not isolate JIT state and no failing sample has a matching allocation or scheduler trace. No evidence establishes a ranking defect, shared fixture mutation or one cause for the historical misses. Keep #0083 open. Capture JFR compilation, GC and CPU samples around the next miss and compare the same test order and heap. Do not infer Android speed.
