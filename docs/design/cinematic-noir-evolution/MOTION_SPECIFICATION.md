# Motion specification

Use short, purposeful transitions. Preserve current navigation timing and interactions until implementation verifies call paths. Durations below start from the requested ranges.

| Event | Duration | Curve / behavior |
|---|---:|---|
| Press feedback | 90 ms | Standard ease-out; subtle 0.98 scale or tonal change; release reverses; never delay click |
| Selection state | 150 ms | Fast ease-out; indicator color/position, interrupt at latest target |
| Tab change | 200 ms | Fade-through with small 4 dp translation; preserve each tab state |
| Expand/collapse | 220 ms | Standard emphasized; animate measured bounds; keep scroll anchor stable |
| Bottom sheet | 260 ms | Decelerate open, accelerate close; gesture can interrupt both directions |
| Dialog | 180 ms | Fade + 0.98→1.0 scale; no overshoot |
| Screen transition | 240 ms | Shared-axis X for nested flow, fade-through for peers; immediate back under reduced motion |
| Shared artwork | 320 ms | Container transform only when source/target identity matches; crossfade fallback |
| Player overlay | 150 ms | Alpha and slight vertical offset; auto-hide uses existing timer; controls remain immediately reachable |
| Chart appearance | 180 ms | One-shot clipped reveal; no per-frame value count-up |

Curves: standard cubic ease-out for appearance, ease-in for exit, emphasized only for sheet/large movement. State updates interrupt current animation and settle to latest state. Back navigation and playback actions never wait for decorative motion. Shared artwork uses stable anime identity and a placeholder crossfade if image loading lags; never infer identity from URL alone. Haptics are optional and reserved for confirmed destructive action, completed selection, or seek step; respect system settings and do not vibrate for every press. During playback, hide static overlay quickly; do not blur, recolor or run continuous effects on video. Reduced motion removes spatial transforms, shared transitions and chart reveals; retain immediate state changes and essential progress feedback.
