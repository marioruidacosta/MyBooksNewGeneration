# Android themes: design

Approved by the user on 2026-11-29 (short design for a small change).

## Intent

The website has seven looks; the Android app only follows the phone's light or dark mode, or the wallpaper's colours.
The user wants the Android app to offer the same looks, so both apps can look alike.

## Goals

- Settings → Appearance offers a **Theme** list in place of the "Follow my wallpaper's colours" switch:
  - **Paper**: today's book colours, light or dark as the phone is set. The default.
  - **Night**, **Midnight**, **Bordeaux**: dark.
  - **Sepia**, **Sage**, **Pop Art**: light.
  - **My wallpaper's colours**: Android 12+ only (where `platformColorScheme` gives one); not offered elsewhere.
- The colours come from the website's looks (`web/src/theme.css`: `:root[data-theme='night']`, the `data-palette`
  blocks for Midnight and Bordeaux, `data-theme='sepia'`, `'sage'`, `'popart'`), mapped onto Material colour schemes.
- The choice is kept on the device (the existing `SettingsPreferences` through `Appearance`), never synced.

## Non-goals

- No syncing of the theme between devices (the user's call: each device keeps its own).
- Pop Art on Android is its colours only (red, yellow, black on cream), without the website's comic dots and thick
  outlines.
- The ebook reader's own page colours and the launch intro stay as they are.

## Constraints

- After the update nothing changes until a theme is picked: a phone with "Follow my wallpaper's colours" on keeps the
  wallpaper's colours; one with it off keeps Paper.
- Text stays readable in every look (contrast of text on paper as on the website).

## Approaches

- **Colours only, onto Material schemes (chosen):** one colour scheme per look, chosen in `MyBooksTheme`. Every screen
  follows at once, at a fraction of the work.
- **Copy the website's layout and effects:** dots, outlines and per-screen styling would mean redrawing many screens.
  Dropped: the cost is far above the gain.

## Left to the builder

- The exact Material role for each website colour (primary, surface, surfaceVariant, outline and so on).
- How the old `appearance.followWallpaper` key turns into the new theme key on first launch.
- How each look is shown in the list (a small swatch beside its name is welcome).
