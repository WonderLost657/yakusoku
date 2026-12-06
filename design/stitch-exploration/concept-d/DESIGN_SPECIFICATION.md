# Concept D — Cinematic Noir (Design Specification)

- **Stitch Project**: Yakusoku — Design Exploration (`871081121855311648`)
- **Screen ID**: `43b7ee2652b04954b238eb7a44a63b2d`
- **Canonical Stitch Canvas URL**: https://stitch.google.com/projects/871081121855311648?node-id=43b7ee2652b04954b238eb7a44a63b2d
- **Design System ID**: `dd216b4510d9432499bdf3e87ecef9d1` (`Cinematic Noir`)
- **Target Viewport**: `390 × 844` logical mobile viewport (`MOBILE`), native Android Jetpack Compose

## Palette & Contrast

| Token | Hex | Usage |
| --- | --- | --- |
| Canvas | `#090B0F` | Page background, bottom navigation bar, lower hero fade |
| Surface | `#14171D` | Row/item tonal containers (`Picked for your taste`, `New episodes`) |
| Divider | `#24262B` | `1px` editorial hairline dividers, progress bar track |
| Primary Accent | `#D4B475` | Primary CTA fill (`Resume Episode 14`), `3px` progress fill, active bottom nav rule/icon/label, brand knot mark |
| Primary Text | `#F4F3EF` | Titles, headings, wordmark |
| Secondary Text | `#A5A6AD` | Studio/year/dub metadata, tabular timestamps, `8 min left`, unselected bottom nav labels |
| On Accent Ink | `#090B0F` / `#402D00` | Text/icon inside `#D4B475` CTA button |

## Typography (`Manrope`)

- Single versatile geometric sans-serif family (`Manrope`) across weights `400`, `500`, `600`, `700` with `font-variant-numeric: tabular-nums` on timestamps and time remaining.
- Sentence-case labels throughout; zero all-caps eyebrows, zero middle-dot (`·`) strings, zero em-dashes.
- Key scale steps from Stitch design system:
  - `display-lg-mobile`: `32px / 38px`, Bold (`700`), `-0.025em`
  - `headline-lg`: `28px / 34px`, SemiBold (`600`), `-0.02em`
  - `headline-sm`: `18px / 24px`, SemiBold (`600`), `-0.01em`
  - `body-lg`: `16px / 24px`, Regular (`400`)
  - `body-md`: `14px / 20px`, Regular (`400`)
  - `body-sm`: `12px / 18px`, Regular (`400`)
  - `label-lg`: `14px / 20px`, Medium (`500`)
  - `label-md`: `12px / 16px`, Medium (`500`)

## Layout & Synthesis Notes

1. **Header & Android Insets**: Clean Android status bar (`12:45`), transparent floating top bar with top `72px` gradient fade (`rgba(9,11,15,0.65)` to transparent), `Yakusoku` wordmark on left, and single `Search` action (`48dp` target) on right. Redundant Settings icon removed from Home (Settings stays under `You`).
2. **Hero Composition**: Compact `324px` (~38% height) 2D cel-shaded anime key art for *Frieren: Beyond Journey's End* framed in the right third so the left-aligned title, `Madhouse, 2023, English dub`, full synopsis, and `#D4B475` `Resume Episode 14` button (`8 min left`) sit over uncluttered dark valley space.
3. **Continue Watching**: Immediately visible above the fold as `16:9` widescreen 2D anime stills with `3px` `#D4B475` bottom progress bars over `#24262B` tracks, understated `English dub` only on verified dubbed titles (*The Apothecary Diaries*, *Dandadan*), and clean wrapping on *Orb: On the Movements of the Earth* without inventing a Dub label.
4. **Picked for your taste**: Asymmetric editorial spotlight (`3:4` *Delicious in Dungeon* with `Trigger, English dub` and `Matches Fantasy & Adventure`) paired beside 3 stacked `#14171D` rows separated by `1px` `#24262B` hairlines (*Vinland Saga*, *Mushishi*, *Monster*).
5. **Seasonal highlights & New episodes**: `2:3` anime poster strip (*Solo Leveling: Arise from the Shadow*, *Sakamoto Days*, *Blue Box*, *Witch Hat Atelier*) followed by compact `#14171D` `New episodes` rows with `48dp` rounded-square thumbnails, `1px` `#24262B` dividers, and subtle chevrons.
6. **Bottom Navigation**: Flush `#090B0F` bar with `1px` `#24262B` top rule, 5 destinations (`Home`, `Explore`, `Library`, `Schedule`, `You`), understated `2px` `#D4B475` top indicator line on `Home`, and Android gesture pill clearance.
