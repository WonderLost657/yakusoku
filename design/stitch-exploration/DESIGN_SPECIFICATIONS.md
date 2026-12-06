# Yakusoku — Google Stitch Design Exploration

- **Stitch Project**: Yakusoku — Design Exploration
- **Project ID**: `871081121855311648`
- **Project URL**: https://stitch.google.com/projects/871081121855311648
- **Target Viewport**: `390 × 844` logical mobile viewport (`MOBILE`), native Android Jetpack Compose target
- **Shared Prototype Content**:
  - **Featured**: *Frieren: Beyond Journey's End* (`Madhouse, 2023`, Episode 14 resume, `8 min left`)
  - **Continue watching**: *The Apothecary Diaries* (`Episode 19`, `18:12 / 24:00`, 76%), *Orb: On the Movements of the Earth* (`Episode 7`, `09:40 / 24:00`, 40%), *Dandadan* (`Episode 5`, `21:15 / 24:00`, 88%)
  - **For you / Curated**: *Delicious in Dungeon*, *Vinland Saga*, *Mushishi*, *Monster*
  - **Discovery / Seasonal**: *Solo Leveling: Arise from the Shadow*, *Sakamoto Days*, *Blue Box*, *Witch Hat Atelier*
  - **New episodes**: *Medalist* (`Episode 11, 2 hours ago`), *Zenshu* (`Episode 9, 5 hours ago`), *Dr. Stone: Science Future* (`Episode 10, Yesterday`)

---

## Screen Inventory

| Concept | Screen ID | Design System ID | Canonical Screen URL | Local Artifacts |
| --- | --- | --- | --- | --- |
| **A — Cinematic Minimalism** | `82dfce13bc6b43ecae0295e441408cd2` | `122eaf8bf8604700bcf82144936a2080` | https://stitch.google.com/projects/871081121855311648?node-id=82dfce13bc6b43ecae0295e441408cd2 | `concept-a/82dfce13bc6b43ecae0295e441408cd2.png`, `.html` |
| **B — Japanese Editorial** | `d5196a1c12f244738befb8624b647c2d` | `430725a8cb0a48c4a67c74298e1b64f4` | https://stitch.google.com/projects/871081121855311648?node-id=d5196a1c12f244738befb8624b647c2d | `concept-b/d5196a1c12f244738befb8624b647c2d.png`, `.html` |
| **C — OLED Luxury** | `b6e2c16f8a674befb95f6c1996c949bb` | `15617848781533606807` | https://stitch.google.com/projects/871081121855311648?node-id=b6e2c16f8a674befb95f6c1996c949bb | `concept-c/b6e2c16f8a674befb95f6c1996c949bb.png`, `.html` |
| **D — Cinematic Noir** | `43b7ee2652b04954b238eb7a44a63b2d` | `dd216b4510d9432499bdf3e87ecef9d1` | https://stitch.google.com/projects/871081121855311648?node-id=43b7ee2652b04954b238eb7a44a63b2d | `concept-d/43b7ee2652b04954b238eb7a44a63b2d.png`, `.html`, `DESIGN_SPECIFICATION.md` |

---

## Concept Specifications

### Concept A — Cinematic Minimalism
- **Color Tokens**:
  - Background: `#0C0F14`
  - Secondary Surface / Bottom Nav: `#141922` (`surface_container_low: #191c21`, `surface_container: #1d2025`)
  - Hairline Divider: `#1E2532`
  - Text Primary: `#F4F6F9` (`on_surface: #e1e2ea`)
  - Text Secondary: `#949EAE`
  - Primary Accent: `#E66C37` (warm cinema amber-vermilion)
- **Typography**:
  - Display & Section Headings: `Plus Jakarta Sans` (600/700, `-0.02em` display tracking)
  - Body, UI Labels & Tabular Timestamps: `Inter` (400/500/600, `tabular-nums`)
- **Layout & Navigation**:
  - Translucent dark-gradient top bar with `Yakusoku` wordmark + Search + Settings.
  - Compact ~40% edge-to-edge hero bleeding to `y = 0`, fading cleanly into `#0C0F14`, leaving `Continue watching` (`16:9` widescreen stills with `2px` bottom progress bars) immediately visible above the fold.
  - Varied shelves below: asymmetric `For you` spotlight (`3:4` feature + 3 stacked tonal rows), `Trending this season` portrait strip, and `New episodes` hairline-separated typographic rows.
  - 5-tab flat bottom bar (`Home`, `Explore`, `Library`, `Schedule`, `You`) with active `#E66C37` top bar rule.
- **Jetpack Compose Fit**: Direct translation via `LazyColumn` + edge-to-edge `Box` vertical gradient scrim, `HorizontalPager`/featured `Row` for asymmetric spotlight, `LinearProgressIndicator` on thumbnail bottom, and standard Material3/custom `NavigationBar`.

### Concept B — Japanese Editorial
- **Color Tokens**:
  - Background (Gallery Paper): `#F5F6F4`
  - Secondary Surface: `#EAECE8`
  - Hairline Rules: `#D6D9D4`
  - Text Primary (Sumi Ink): `#111314`
  - Text Secondary: `#5A6065`
  - Primary Accent: `#C8372D` (Japanese vermilion seal)
- **Typography**:
  - Masthead, Featured Title & Headings: `Newsreader` (400/500, `-0.02em` display tracking)
  - Body, UI Labels & Tabular Timestamps: `IBM Plex Sans` (400/500/600, `tabular-nums`)
- **Layout & Navigation**:
  - Solid `#F5F6F4` masthead with `1px` bottom ink hairline, vermilion square seal beside `Yakusoku`, Search icon, and circular `You` monogram button.
  - Asymmetric magazine opening spread: right-aligned `4:5` framed artwork paired with open left margin, bold serif title, solid sumi-ink `Resume Ep. 14` button, and thin `#C8372D` progress rule.
  - `Continue watching` uses structured vertical ledger rows (instead of a horizontal card strip) separated by `1px` `#D6D9D4` hairlines.
  - Varied shelves below: staggered 2-column `For you` gallery grid (zero card borders), `Seasonal index` `2:3` poster strip, and compact typographic `New episodes` rows.
  - 4-tab bottom bar (`Home`, `Explore`, `Library`, `Schedule`) with `You` elevated to the top masthead.
- **Jetpack Compose Fit**: Clean `Row`/`Column` asymmetric layout, `HorizontalDivider(thickness = 1.dp)`, zero elevation/shadow overhead, and crisp light-mode editorial typography. Note: Moving `You` to the top masthead changes the 5-tab bar structure unless adapted or offered as a navigation option.

### Concept C — OLED Luxury
- **Color Tokens**:
  - Background & Bottom Bar: `#000000` (true OLED black)
  - Subtle Tonal Row Surface: `#0B0B0D`
  - Hairline Separator: `#1A1A1E`
  - Text Primary: `#F2F2F5` / `#F7F7F5`
  - Text Secondary: `#9E9EA6` / `#8A8D93`
  - Primary Accent: `#D4B475` (brushed champagne gold)
- **Typography**:
  - Single versatile geometric sans family: `Manrope` (400/500/600/700, tight display tracking, `tabular-nums`)
- **Layout & Navigation**:
  - Pure `#000000` top bar with geometric ring mark, `Yakusoku` wordmark, Search, and Settings.
  - Centered luxury stage: `20dp`-inset `16:10` hero artwork with generous black negative space, center-aligned title/synopsis, and `#D4B475` `Resume Episode 14` CTA (`8 min left`).
  - `Continue watching` horizontal `16:10` stills with `2px` `#D4B475` bottom progress bars and split left/right episode + timestamp line.
  - Varied shelves below: clean `2×2` `Curated for you` portrait gallery grid with generous spacing, wide `16:9` `Seasonal highlights` carousel, and `#0B0B0D` `New episodes` rows with `48dp` square thumbnails.
  - 5-tab pure `#000000` bottom bar (`Home`, `Explore`, `Library`, `Schedule`, `You`) with `1px` `#1A1A1E` top rule and `#D4B475` active state.
- **Jetpack Compose Fit**: Native `Surface`/`Column` on `Color.Black`, optimal OLED battery efficiency, standard 5-destination `NavigationBar`, and effortless scaling for `AnimeScreen`, `SearchScreen`, `ScheduleTab`, and dark-room video playback transitions.
