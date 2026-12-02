# All my quotes, in both apps

## Why

Quotes live on each book's page, so there is no way to reread them together. The user will mostly **browse and reread**
them, and **send one to someone as a picture**; finding one half-remembered quote matters less. Both apps: Android
(KMP/Compose) and the website (the iPhone uses the installed website).

## Goals

- One page with every saved quote, newest first, shown large enough to read like a book.
- Search by words of the quote, the book's title or an author.
- Tapping a quote's book opens that book.
- Share a quote as a picture that looks good when a friend opens it in WhatsApp or Messages.

## Non-goals

- Editing or deleting quotes on this page (the book page does that).
- Choosing part of a long quote to share (could come later, on top of this).
- Sharing as text, tags or favourites for quotes, or sorting other than newest first.
- A picture sharer for the iOS app (it gets the page, without Share).
- Any change to the database schema, sync, or the server.

## Anti-goals

- A picture with a missing cover, a missing font or cut text: if the cover can't be painted, the generated cover is
  drawn; the quote is never cut.
- A Share that silently does nothing (Safari refuses a share that isn't straight from a tap).
- Anything leaving the device except the picture the person chooses to send.

## Decided with the user

- **Page: cloth cards (B).** Each quote on its book's cloth colour (the generated-cover colour of its title:
  `coverColorCss(title)` on the web, `coverColorArgb(title)` on Android; light text `--on-cloth` / `#f7f1e6`), with its
  weave. Quote in the book serif; under it the book title (a link that opens the book), the author(s) and `p. N` when
  the quote has a page; a Share button on the card.
- **Picture: paper with the cover (B).** Cream paper (`#fbf7f0`), a band of the book's cloth colour across the top, the
  quote in the serif, ink `#1e1b16`; at the bottom the cover (about 3:2 tall, small shadow) beside the title (italic,
  bold) and author(s) (soft ink `#4e473d`), and `p. N` after the author when there is a page. A small "MyBooks" mark in
  the bottom-right corner, faint (`#80776b`).
- **Long quotes: grow taller, then shrink (B).** The picture is 1080 px wide. It starts 4:5 (1080×1350); if the quote
  at the normal size doesn't fit, the picture grows taller, up to 9:16 (1080×1920); only past that does the quote's
  type size step down until it fits (down to a floor; at the floor the picture still grows past 9:16 rather than cut a
  word). Quotes are at most 2,000 characters (`MAX_QUOTE_LENGTH`).
- **Website picture drawn on a canvas by hand** (not a DOM-snapshot library): no new dependency, the same on every
  browser, and the grow/shrink rule is plain arithmetic that tests can check.

## Approaches (for the website picture)

- **A. Canvas 2D, drawn by hand. Chosen.** About 150 lines; Literata is already loaded (`@fontsource-variable/literata`);
  output `canvas.toBlob('image/png')`.
- **B. A hidden HTML card photographed by html-to-image or similar.** Easy to restyle with CSS, but a new dependency, and
  Safari on the iPhone (the main use) often loses web fonts and images on the first capture.

Android has one sensible way: the picture drawn off-screen into an `ImageBitmap` and handed to the existing
`ImageSharer` (as Year in review hands its picture). My call, after the builder check: drawn the way the web draws its
canvas (a `CanvasDrawScope` over a 1080-wide `ImageBitmap`, text laid out with a `TextMeasurer`), not by recording an
on-screen card with `rememberGraphicsLayer()`, because a recorded card comes out at the device's density rather than
1080 px, and Compose `Text` could wrap differently from the layout that decided the height and cut the quote.

## Placement (my call)

- **Website:** route `/quotes`, title "Quotes". Header nav link "Quotes" (after "Tidy up", before "Year in books"); on
  the phone, a row in the More sheet with `'/quotes'` added to `MORE_PATHS` in `web/src/shell/BottomBar.tsx`.
- **Android:** a "Quotes" row in `MoreScreen` ("Every quote you've saved", a quote icon), a `Routes.QUOTES = "quotes"`
  destination in `MyBooksNavHost`.

## The page (both apps)

- Heading "Quotes" with the count when there are any: "Quotes · 128" (my call).
- Search box "Search words, book or author". Matching ignores case and accents (`searchKey` in both apps); every word
  typed must appear somewhere in the quote, the title or the authors (my call: the library search behaves so). The count
  shows the matches while searching ("3 of 128").
- Newest first by `dateAdded`, then by id; a quote whose book is gone (deleted) is not shown.
- Empty library of quotes: "No quotes yet. Add one from a book's page, or highlight a passage while reading." No match:
  "No quotes match."
- Live: a quote added, edited or deleted elsewhere (another tab, sync) shows up without reloading.
- The list renders the first 60 cards and a "Show more" for the next 60 on the website (my call; a commonplace book of
  hundreds of quotes stays fast); Android uses a lazy list.
- Tapping the title opens the book page (`/book/$id` on the web, `Routes.BOOK` on Android).

## Sharing

- **Share opens a preview first** (my call): a dialog (web) / sheet (Android) showing the finished picture, with
  "Send" and "Close". Two reasons: the person sees what the friend will get, and on the iPhone `navigator.share` only
  works straight from a tap, so the picture must be ready before the tap that sends it.
- **Website send:** if `navigator.canShare({ files: [file] })` is true, `navigator.share({ files: [file] })` with
  `file = new File([png], '<title>-quote.png', { type: 'image/png' })` (title made filename-safe); the person cancelling
  (`AbortError`) is not an error. Otherwise the PNG downloads (an `<a download>` of an object URL) and the dialog says
  "Saved as <name>". Any other failure: "Couldn't share: <message>".
- **Android send:** `LocalPlatformServices.current.imageSharer.share(bitmap, name)`; failure shows the snackbar
  "Couldn't share: …" as Year in review does. No `imageSharer` (iOS): no Share button.
- **The cover in the picture:**
  - Website: the book's own photo (`coverUrl === 'photo'`) comes from the kept copy (`photoCache` `savedPhoto`) or its
    signed link; an `https:` link cover is fetched with CORS (`fetch(url, { mode: 'cors', referrerPolicy:
    'no-referrer' })`, then `createImageBitmap`). Open Library allows this; Google Books does not (checked 2 Dec 2026).
    Any failure, or no cover, draws the generated cover: a cloth-colour rectangle with the title in light serif.
  - Android: the cover is loaded first with its own Coil request (`allowHardware(false)`, so it can be drawn into a
    bitmap), the same source `BookCover` uses (photo or link); the picture is drawn only once that request has
    finished. Failure or no cover draws the generated cover (cloth colour with the title), so it is never blank.
- **Fonts:** the website waits for `document.fonts.load()` of the Literata faces used before drawing. Android uses its
  serif (`FontFamily.Serif`); the two pictures match in layout and colours, not letter for letter (my call: no font
  bundled into the app for this).

## The picture's layout (shared numbers)

Both apps use the same numbers (in px of the 1080-wide picture; Android draws at the same pixel size):

- Band 28 high. Margins 96 left/right, 120 top (below the band), 96 bottom.
- Quote: serif, 54 normal size, line height 1.4, left-aligned, ink. Steps down by 4 to a floor of 30.
- 64 gap, then the credit row: cover 120×180 with 40 gap to its right, title (serif italic bold 38) and author line
  (sans regular 32, soft ink; ` · p. N` appended); credit lines 1.3 high, 8 between title and author. Credit text wraps at most to 2 lines each, with "…" past that.
- "MyBooks" mark: 26, bottom-right, 40 from the edges.
- Height = band + top + quote block + gap + credit row + bottom, at least 1350; while above 1920, step the quote size
  down; at the floor, the height is whatever fits.
- The layout function is pure: (quote text, title, authors, page, measure-text function) → size, lines and positions.
  The web's lives in its own module and is unit-tested with a fake measurer; Android's mirrors it in common code and
  is tested the same way. The lines the layout returns are the lines drawn: nothing re-wraps the text afterwards.

## Constraints

- Free; no new dependencies (web or Android).
- Website: React 18 + TypeScript, TanStack Router, Vitest + Testing Library; quotes from the local store
  (`web/src/sync/store.ts`, today `quotes(bookId)`; a new `allQuotes()` returning every live quote whose book is live).
- Android: Room `QuoteDao` gets a query for all live quotes with their book's title, authors and cover, newest first,
  as a `Flow`; `QuoteRepository.observeAll()` maps it. The query goes through `SyncingQuoteDao` (which wraps
  `QuoteDao`) too. The page's search is in memory, every word (not the library search's whole-phrase `LIKE`).
- Keep `docs/privacy.html` true: nothing new leaves the device except the picture the person sends, and link covers
  fetched from their usual hosts.

## Left to the builder

- Component and file names; how the preview dialog/sheet is built from existing pieces (`Dialog` on the web).
- The quote icon, the exact cloth-card spacing on the page, and how the weave is drawn on the cards.
- Whether the web layout function's lines come from canvas `measureText` directly or a cached measurer.
