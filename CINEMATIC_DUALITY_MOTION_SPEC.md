# Cinematic Duality motion specification

V4G.1 centers the floating capsule above the bottom bar on a transparent alignment row. Each phone segment starts at 108 dp and grows with translated text. The tablet rail keeps the compact vertical variant in its existing slot. Both use a graphite capsule, a 1 dp divider outline, 2 dp shadow and champagne indicator inset by 4 dp. The corner radius uses the smaller segment dimension. Measured bounds drive translation after resizing and RTL reversal. Two equal, intrinsic-size segments have a minimum 48 dp hit area. Video Library and Menu Book accompany localized labels. A single champagne indicator moves over graphite. Radio selection is exposed to accessibility services, and tapping the selected segment does nothing.

One Compose transition targets the current medium and Voyager tab. A child transition drives the selector and changing navigation artwork. Selection, preference writes and content loading start immediately. Only drawing waits for the entry offset. The timings below use normal system speed.

| Time | Behavior |
|---|---|
| 0–150 ms | Icon and text colors move between silver and ink using selection feedback easing. |
| 0–220 ms | The inset indicator moves one segment using emphasized easing. The rail moves vertically. |
| 0–140 ms | Outgoing content fades with accelerating easing. Its semantics and pointer input are blocked. |
| 80–280 ms | Library and Schedule/Updates artwork and labels crossfade inside the current controls. |
| 100–320 ms | Incoming content fades and travels 20 dp from the Manga side for Manga, opposite for Anime. Horizontal motion mirrors in RTL. |

Home, Explore, Library and Schedule/Updates map across media. You keeps its key. Anime search has no separate Manga tab. Leaving search restores the saved Manga destination and returning restores the Anime query. Standard tab changes retain their short vertical motion. The reader, player and root navigator do not participate.

Voyager owns tab saveable state. Manga Home and Explore each retain their current catalogue in a tab screen model. Changing filters cancels the prior job. No artwork copy, capture, overlay or shared-element animation is involved. Reduced motion, minimal intensity or zero animator scale skips directional effects. Physical review must check timing, contrast during movement, rail layout and reversal on real hardware.
