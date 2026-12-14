# M4.5A · Reading observations

The active profile owns the database. A source, local manga ID and SHA-256 of the source locator identify a reading edition. No raw locator, image, query or chapter text enters YTIE. Chapter IDs are subordinate to that edition. Reading consent defaults off. Global and extension incognito suppress recording.

ReaderActivity samples the centre of the focused, resumed viewer every 750 ms after successful image readiness. It requires the exact page instance in the current generation of the current chapter. Both pager and continuous holders clear failures. Recycled webtoon holders clear bindings. Requests, loader completion, prefetch and progress alone never qualify.

A ViewModel UUID survives rotation. VISIBLE means sampled exposure only. ENGAGED requires another page in the same chapter after intervening user input within ten seconds. After five minutes without activity, fresh input starts another session. The database deduplicates each kind per session and chapter. These conservative cutoffs are heuristics. Single images, short visits and rapid scrolling can be missed. No duration, speed, completion, dislike or historical session is inferred.

M5 may count distinct ENGAGED sessions by actual source after deletion and retention, excluding imported data. Do not use VISIBLE alone or modify anime playback metrics.

## M4.5C · BehaviourSense

Require navigation in two distinct sessions with the same work feature. Count at most one positive unit per work and feature and retain up to four recent supporting observations. Confidence 0.4 and magnitude 0.55 are conservative defaults. The ledger uses an empty playback baseline. No reliable reading-speed baseline exists. Absence, failures and interruptions have no polarity.
