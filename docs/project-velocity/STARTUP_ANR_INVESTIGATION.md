# Startup ANRs remain open

The [release record](../design/cinematic-noir-evolution/RELEASE_ISSUES.md) describes API 37 x86_64 black screen and incomplete process startup (#0052) and historical interim ANR (#0056). No matching main stack establishes a shared cause. Later Home display cannot clear either. Separate launcher, Play services and System UI incidents by PID, package and timestamp.

Only stopped Medium_Phone_API_37.0 was listed. Device open failed twice with “Agent tools failed to start (exit code 1).” Daemon log ended in an earlier shutdown. No launch or new app failure observed. No reliable physical hardware, ANR dump or fresh Perfetto trace.

On disposable hardware record a cold trace with sched, binder, disk, activity, view and ART tracks. Preserve the affected PID and elapsed time. Immediately capture locally with adb shell dumpsys activity lastanr and adb bugreport. Restrict access and redact before sharing. Match process start, provider install, App, main executor, first draw and usable content. For blocked main identify lock owner, binder peer, SQLite open/migration or class load. For runnable main compare CPU starvation, GC and memory pressure. Separate offline Firebase restoration, extension scanning and media load with paired traces. Repeat same fixture after a confirmed fix. No timeout change. No evidence yet of a specific deadlock or app cause.
