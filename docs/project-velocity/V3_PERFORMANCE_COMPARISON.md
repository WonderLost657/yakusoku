# V3 host comparison

Linux x86_64, JDK 17 Gradle debug unit tests, 512 MiB test heap, release Rust example and synthetic V1 manga inputs. Start with [reproduction](STAGE_V3_HANDOFF.md). Run `python3 ytie/report.py` after compare.py. Timings are milliseconds. No Android performance claim.

## Full catalogue

A uses the original Kotlin implementation. B uses optimized Kotlin. E uses optimized Kotlin with one host JNI call for final MMR selection. Each call starts at the in-memory catalogue and includes extraction, filtering, stable ranking, explanation materialization and, for E, conversion and validation. No database, network, UI, dispatcher scheduling or art loading. The catalogue repeats two genre pairs and excludes every tenth row by library policy. Limit 20.

Five fresh JVM test forks. Rotate a seeded permutation of backend order per size, preserve the first timed observation, discard six warmups and retain 50 samples per backend per fork. Each cell gives first timed call / median / P95. First call is the median of five initial calls after constructing a reference, not process launch. Median is the median of run medians. P95 uses nearest rank over 250 warm observations. Percentage reductions use paired percentile intervals over all 3,125 resamples of five run medians. Negative means slower.

|Rows|A Kotlin|B Kotlin|E hybrid|B vs A % [95%]|E vs B % [95%]|
|---|---|---|---|---|---|
|100|102.256/10.004/22.144|19.677/5.150/11.400|23.222/4.232/8.589|48.5% [44.3, 57.2]|17.8% [0.9, 31.1]|
|240|22.740/11.708/23.985|6.442/4.631/10.033|6.845/4.075/8.923|60.4% [60.4, 64.7]|12.0% [-0.5, 15.4]|
|500|23.385/14.646/33.018|7.740/6.135/11.734|6.323/5.685/11.822|58.1% [58.1, 68.4]|7.3% [3.6, 11.8]|
|1000|24.922/19.116/33.189|9.696/6.710/12.027|10.234/6.084/14.323|64.9% [53.7, 65.7]|9.3% [-6.6, 9.3]|
|5000|80.613/41.499/78.359|24.197/11.532/25.000|26.853/12.042/26.982|72.2% [69.7, 73.2]|-4.4% [-4.4, 4.5]|

|Rows|A median range|B median range|E median range|
|---|---|---|---|
|100|5.820–13.559|3.063–7.549|2.508–5.614|
|240|7.912–17.245|2.792–6.282|2.801–6.312|
|500|12.901–16.204|4.095–6.549|3.949–6.081|
|1000|10.114–21.649|3.484–10.021|3.479–9.823|
|5000|35.688–45.430|9.846–13.347|9.716–13.663|

## Host native boundary

D is Rust computation inside E, including frame validation and output vector creation. Packing includes Kotlin sorting, tie ordering and local identifier assignment. JNI remainder subtracts kernel time from the bridge call and includes array copies, allocation and timer costs. Unpack includes Kotlin validation and result mapping. Same first / median / P95 convention. Component quantiles do not sum.

|Rows|Pack|D Rust MMR|JNI remainder|Unpack|
|---|---|---|---|---|
|100|5.231/0.589/1.360|0.045/0.051/0.073|0.101/0.013/0.022|0.616/0.049/0.080|
|240|0.908/0.547/1.423|0.070/0.066/0.098|0.032/0.015/0.024|0.063/0.034/0.068|
|500|0.365/0.325/0.672|0.077/0.072/0.086|0.018/0.015/0.023|0.019/0.015/0.021|
|1000|0.387/0.286/0.557|0.074/0.068/0.084|0.015/0.014/0.019|0.016/0.014/0.025|
|5000|0.375/0.176/0.335|0.069/0.041/0.076|0.014/0.012/0.017|0.017/0.005/0.015|

## C · Python development replay

CPython 3.14.4. One host run with first call / median / P95 from 40 warm samples after six warmups. JSON decoding is outside timing. Rebuild structured observations, signals and vectors on the JVM fixture metadata, then retrieve, score and diversify. Python stops at explanation inputs. No runtime selection inference from these values.

|Rows|Total|Preparation|Prepared rank|
|---|---|---|---|
|100|32.480/18.557/22.832|7.068/3.680/4.686|25.412/15.056/17.978|
|240|36.569/37.390/104.651|9.083/9.215/20.527|27.486/28.182/70.345|
|500|117.269/54.341/58.194|31.331/19.446/21.388|85.938/34.803/37.359|
|1000|85.756/73.608/92.470|39.009/32.471/41.185|46.747/40.605/59.171|
|5000|278.487/390.470/685.267|167.638/228.247/401.881|110.848/145.833/300.209|

## Independent stage probes

V1 harness, median milliseconds on original / optimized paths. The standalone normalize probe deliberately bypasses batch reuse. Dedup adds 10% duplicates. Score covers the entire pool without retrieval. MMR starts with eligible scores and includes sorting. Rank starts with prepared rows and uses real retrieval caps. Separate loops are sensitive to JIT, GC and host load. Prefer the interleaved comparison for backend selection.

|Rows|Normalize|Dedup|Retrieve|Score|MMR|Rank|Catalogue|
|---|---|---|---|---|---|---|---|
|100|3.485/12.049|0.104/0.101|1.666/3.956|1.146/1.710|2.008/3.880|4.778/4.896|6.660/4.106|
|240|6.463/5.395|0.058/0.089|1.846/2.003|1.545/2.680|1.749/1.915|4.903/7.955|10.022/7.101|
|500|10.463/10.482|0.123/0.218|3.438/4.871|1.641/3.858|1.243/1.508|6.366/6.282|9.315/5.899|
|1000|8.387/11.419|0.132/0.166|3.313/7.413|1.441/4.800|2.088/2.039|5.094/8.245|11.929/9.168|
|5000|41.915/49.200|2.829/2.903|24.903/28.180|8.754/19.377|5.190/9.183|19.997/26.917|37.216/28.999|

## Decision

Keep B. Across these fixtures B reduced median time 48.5–72.2% against A. E improved B by 17.8% at 100 and 12.0% at 240, then lost 4.4% at 5,000. Its P95 was higher at 500, 1,000 and 5,000. No tested size met the 20% median rule across five runs. No threshold or device rollout. An earlier single loaded run suggested a 29.1% gain at 100, while another single run measured 19.6%. The result was sensitive to JVM conditions. V2 sparse normalization remained slower in a separate regression run. A larger port would also have to pay for taxonomy, profile and identity transfer and validation.

The first standalone 5k normalization and MMR probes became slower despite lower allocations and fewer pair comparisons. No claim of isolated kernel speedup. The [allocation report](CATALOGUE_OPTIMIZATION_REPORT.md) and paired end-to-end runs support the combined change on repeated metadata. The loaded Python run reached 1,009.712 ms median at 5k. Use the separate run above for reproducibility. The first JNI timing includes first use of the example library when reached. No measurement here covers Android process startup, dispatch, battery, peak PSS or sustained thermal conditions.
