# Six looks

Approved by the owner on 2026-12-27 from a drawn mockup of Home, a book page and Community in every look.

## Why

The looks before this were one design in different paint: the same serif, the same corners, the same bars. Classic, the
default, copies Goodreads. Each new look has its own typefaces, its own shapes and one detail nobody else has.

## The looks

| Look | Typefaces | Shapes and colours | Its one detail |
|---|---|---|---|
| **Libravio** (light and dark, as the device is) | Literata, Figtree | The owl's petrol bars, beak yellow buttons, russet progress; round | The open tab looks through the owl's glasses |
| **Reading Room** (dark) | EB Garamond, Alegreya Sans | Bottle green, walnut bars, brass | Covers being read stand on a lit walnut shelf |
| **Azulejo** (light) | Marcellus, Albert Sans | Cobalt on white, square, double frames | A band of tiles under the bar; a book page's tiles are painted in the book's own colour |
| **Card Catalogue** (light) | Zilla Slab, Courier Prime | Cream cards on grey green, wooden bars | Every section is an index card with its tab and red line; the day a book was started is stamped |
| **Paperback** (light) | Archivo | White, black, square | A page opens with one block of its own colour, in big letters |
| **Ink** (light) | Source Serif 4 | Only black and only white | What is left to read is printed hatching |

- **Classic stays** as it is, with its Light, Dark and "Use system setting". On Android "My wallpaper's colours" stays too.
- In Ink, real covers keep their colours. Only the covers the app draws itself are black.
- Standard controls stay standard: a look changes type, colour, corners, lines and its one detail, never where things are
  or how they work.
- The same on Android and the website.

## Who gets which look

- Someone new starts with **Libravio**.
- Someone who already uses the app and never chose a look had Classic, and keeps it.
- Looks no longer offered move to the nearest: Paper and Dusk to Libravio, Night and Midnight to Reading Room, Sepia to
  Card Catalogue, Ocean to Azulejo, Graphite to Classic dark. Ink keeps its name.

The choice stays on the device and is never synced, as before.

## How

- **Website:** `appearance.ts` lists the looks. `looks.css`, loaded after `theme.css`, holds the six. `theme.css` keeps the
  layout and Classic. Typefaces come from npm (Fontsource) and are served from the site; a browser loads only the files of
  the look it shows.
- **Android:** `Looks.kt` holds the colours, `LookStyle` what Material's colour roles don't cover (bars, typefaces,
  corners, card frames, the one detail). The typefaces are in `composeResources/font`, cut to Latin letters.
- All typefaces are under the SIL Open Font License; the licence notices go with the apps.

## Checks

- Text is 4.5:1 or more on its background (3:1 when large or an icon), checked by tests in every look.
- Error red and the accent must be easy to tell apart, and so must the shelves' colours.
- Pictures of every look on both apps: Home, a book, Community, Statistics, Settings, a sheet with an error, and the
  website's wide page.
