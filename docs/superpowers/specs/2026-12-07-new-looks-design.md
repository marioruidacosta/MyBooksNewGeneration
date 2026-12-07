# New looks — design (short)

**Why.** The owner finds the current looks weak: Paper is brown, contrast is low, and Bordeaux, Sage and Pop Art
are not liked. The wallpaper look works best on Android. Android and the webapp must offer exactly the same looks,
with the same colours.

## Decided by the owner
- **Paper** becomes "Warm ivory" (mockup C): follows the device light/dark.
  - Light: paper `#FBF9F4`, surface `#F0ECE3`, ink `#222222`, soft ink `#5A5652`, accent `#B3462E` (on accent white),
    soft accent `#F6DDD5` / `#7E2E1C`.
  - Dark: paper `#1A1A1A`, surface `#262524`, ink `#EEEAE4`, soft ink `#B0AAA2`, accent `#F08A6E` (on accent `#2A0E06`),
    soft accent `#4A2A21` / `#FAD3C7`.
- **Keep:** Night, Midnight, Sepia; My wallpaper's colours (Android only, as today).
- **Remove:** Sage, Bordeaux, Pop Art (with Pop Art's special web rules).
- **Add** (fixed, not following the device), colours as in the mockups:
  - Ink (light): `#FFFFFF` / `#F2F2F2`, ink `#000000`, soft `#3D3D3D`, accent `#C62828`.
  - Graphite (dark, true black): `#000000` / `#161616`, ink `#FFFFFF`, soft `#B5B5B5`, accent `#4DD0E1`.
  - Ocean (light): `#EEF6F8` / `#DCEBEF`, ink `#0D2A3A`, soft `#3F5A68`, accent `#00796B`.
  - Dusk (light): `#F6F2FA` / `#EAE2F3`, ink `#2A1B3D`, soft `#5D4E70`, accent `#6A3FB5`.
- Painting-style looks: dropped.

## Rules (both apps)
- Same list, same order, same colours in Android (`Looks.kt`, `Theme.kt`) and web (`appearance.ts`, `theme.css`,
  `index.html` first paint).
- Order: Paper, Night, Midnight, Sepia, Ink, Graphite, Ocean, Dusk, (My wallpaper's colours).
- Someone whose saved look was removed gets Paper (Android already does this; web falls back to Paper too).
- Contrast, enforced by tests in both apps: text and soft text ≥ 4.5:1 on paper and surfaces; accent text ≥ 4.5:1;
  outlines ≥ 3:1. Night, Midnight and Sepia are adjusted only where they fail this.
- Remaining palette slots (deeper paper, rules, gold, error, status colours) are filled by the builder in the same
  spirit, inside the contrast rules.

## Approaches
1. **Palette tables only** (chosen): new looks are plain colour sets in the existing palette structures; no special
   per-look effects (Night keeps its own). Small, testable, the same in both apps.
2. Per-look special effects (as Pop Art had): more character, but more code per look and harder to keep identical.

## Also decided
- Forest dropped: almost the same as Night.
- Default look is Paper in both apps (the web defaulted to Night).
