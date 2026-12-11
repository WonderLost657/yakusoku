# Design review — Stage B amendments

Stage A visual direction is approved. These amendments govern Stages C–H; Stage B builds shared foundations only.

## Home

- Preserve approved cinematic hero and Yakusoku branding.
- Continue Watching uses horizontally scrollable landscape cards.
- Give editorial, personalized and seasonal collections distinct visual cues.
- Avoid repeating a title where the hero and card already identify it.

## Explore and Search

- Keep editorial genre tiles and strengthen search-field prominence.
- Make active filters individually removable.
- Keep result rows compact and clearly interactive.

## Anime Details

- Preserve the cinematic backdrop and poster composition.
- Start with a compact synopsis and provide expansion.
- Use a collapsing header where the current Compose structure supports it.
- Keep playback and episode controls readily accessible.

## Video Player

- Improve control legibility and effective touch areas.
- Separate timeline seeking from episode navigation.
- Preserve every MPV capability and use consistent vector icons.
- Keep episode, language, subtitle, quality and source controls easy to find.

## Statistics

- Emphasize primary active-viewing-time typography and retain compact genre breakdown.
- Replace the prototype's ten-bar/seven-day mismatch and 56-cell/1–30 mismatch.
- Render production charts from actual data with correct buckets, labels, units and denominators.
- Preserve current analytics definitions.

## Personalization

- Use plain inferred-interest summaries on overview; retain affinity and confidence detail in drill-downs.
- Keep frequently used watching preferences easy to reach.
- Preserve explicit versus inferred labels.
- Explain insufficient evidence neutrally; do not encourage extra viewing.

## Stage B foundation constraints

- Keep alternate application themes and dynamic color behavior intact. Apply Cinematic tokens only to existing Cinematic components and future screen work.
- The existing Manrope assets supply weights 400, 500, 600 and 700. Map requested 650 to 600 (SemiBold); map 700 to Bold. Do not synthesize ExtraBold from Bold.
- Keep legacy radii and broad legacy surface values stable. Add v2-specific shape roles and elevated graphite role to limit existing screen churn.
- Status colors are distinct: sage success, amber warning and coral error. Pair each with text or an icon.
- All shared actions keep at least 48 dp effective targets. Primary player controls use 56 dp in Stage E.
- Text uses natural wrapping. Large-font previews cover 1.6 font scale; native TalkBack and contrast verification remain device acceptance work.
- Motion defaults are available as tokens. Reduced-motion/system animator handling remains in `CinematicMotionProvider`; Stage B does not migrate every route transition.
