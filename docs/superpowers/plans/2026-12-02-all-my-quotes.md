# All my quotes Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A "Quotes" page in both apps: every saved quote newest first on its book's cloth colour, searchable, each shareable as a paper picture with the book's cover.

**Architecture:**
- **Website:** the store gains `allQuotes()`; `web/src/quotes/` gains a pure picture layout, a canvas drawer, a cover loader, a sender and the page with its preview dialog; route `/quotes`.
- **Android:** `QuoteDao.observeAll()` → `QuoteRepository.observeAll()` → `QuotesViewModel` joining live books; a common-code picture layout with the same numbers as the web's; the picture is drawn into a `GraphicsLayer` recorded at 1080 px and handed to `ImageSharer`.

**Tech Stack:** React 18 + TS, TanStack Router, Vitest + Testing Library + fake-indexeddb; Kotlin Multiplatform, Room, Compose Multiplatform 1.12, Coil 3.6, Robolectric.

**Spec:** `docs/superpowers/specs/2026-12-02-all-my-quotes-design.md`

## Global Constraints

- Branch `feature/all-my-quotes`. No new dependencies (npm or Gradle). No schema change, no sync change.
- Web gate: `bash $SP/webgate.sh` must print `WEB GATE OK`; Android gate: `bash $SP/androidgate.sh` must print `ANDROID GATE OK` (`SP` = this session's scratchpad). Chain gate and commit with `&&`, never through a pipe.
- Commits end with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- Copy, verbatim (both apps): page title "Quotes"; heading "Quotes · {n}" (n = all quotes, `toLocaleString('en')` on the web); while a query is typed, "{m} of {n}" under the search box; search placeholder/label "Search words, book or author"; empty "No quotes yet. Add one from a book's page, or highlight a passage while reading."; no match "No quotes match."; button "Share"; preview title "Share quote"; buttons "Send", "Close"; web download "Saved as {file}"; failure "Couldn't share: {message}"; Android More row "Quotes" / "Every quote you've saved".
- Picture numbers (px, both apps): width 1080; min height 1350; story height 1920; band 28; margins 96 left/right, 120 top (below the band), 96 bottom; quote serif 54, line height 1.4, step 4, floor 30; gap 64; cover 120×180, 40 gap to its right; title serif italic bold 38, author sans regular 32, credit lines 1.3 high, 8 between title and author, at most 2 lines each with "…"; "MyBooks" sans 600 26, 40 from the right and bottom edges. Colours: paper `#fbf7f0`, ink `#1e1b16`, soft ink `#4e473d`, mark `#80776b`, band and card = the title's cloth colour, card text `#f7f1e6`.
- Search: every word of the query (split on whitespace, `searchKey`-folded) must occur in `searchKey(text + ' ' + title + ' ' + authors)`.
- Order: `dateAdded` descending, then id descending. Quotes of deleted books are never shown.
- Web paging: 60 cards, "Show more" adds 60.

## Review Focus

1. **A quote with line breaks or one very long word (a URL):** lines keep the breaks; a word wider than the line is split by characters, never drawn past the edge. Pinned by `keepsParagraphBreaks` and `breaksAWordWiderThanTheLine` (Tasks 2, 6).
2. **The iPhone share needing a fresh tap:** Send must call `navigator.share` with no `await` before it. Pinned by `sendSharesWithoutWaiting` (Task 3).
3. **A cover that can't be fetched (Google Books, offline, expired link):** the picture still comes, with the generated cover. Pinned by `aCoverThatFailsGivesNull` (Task 3) and Task 4's real check (a Google Books cover in the harness draws the generated cover).
4. **A book deleted on another device while its quote is listed:** the quote disappears live. Pinned by `allQuotesSkipsDeletedBooks` (Task 1) and `quotesOfDeletedBooksAreHidden` (Task 5).
5. **A title with characters a file name can't hold (`/`, `:`, `?`):** the file is still named. Pinned by `fileNameIsSafe` (Task 3).

---

### Task 1: Web: every quote, and search

**Files:**
- Modify: `web/src/sync/store.ts` (next to `quotes(bookId)` at :405; clear the new memo where `quotesMemo.clear()` is, :919)
- Create: `web/src/quotes/allQuotes.ts`
- Test: `web/src/sync/store.test.ts`, `web/src/quotes/allQuotes.test.ts`

**Interfaces:**
- Produces: `LibraryStore.allQuotes(): Quote[]` (live quotes of live books, newest first, the same array until something changes); `type QuoteItem = { quote: Quote; book: Book }`; `quoteItems(store: LibraryStore): QuoteItem[]`; `matchQuotes(items: QuoteItem[], query: string): QuoteItem[]`.

- [ ] **Step 1: Write the failing tests**

In `store.test.ts` (use its `FakeServer`, `serverBook`, `open`):
```ts
it('allQuotesAreNewestFirst', ...)        // q1 dateAdded 100, q2 300, q3 200 → ids ['q2','q3','q1']; equal dates → higher id first
it('allQuotesSkipsDeletedBooks', ...)     // quote of a book later deleted by the server → gone after idle(); allQuotes() !== the earlier array
it('allQuotesIsTheSameArrayUntilAChange', ...) // two calls → toBe same; createQuote → new array
```
In `allQuotes.test.ts` (plain objects, no store):
```ts
it('matchesEveryWordIgnoringAccents')     // 'diafano queiros' finds the Eça quote 'o manto diáfano da fantasia' (authors 'Eça de Queirós')
it('aWordMissingAnywhereDropsTheQuote')   // 'diafano dickens' → []
it('matchesTheTitle')                     // 'reliquia' → the A Relíquia quote
it('blankQueryKeepsAllInOrder')           // '  ' → same items, same order
```

- [ ] **Step 2: Run to see them fail**

Run: `cd web && npx vitest run src/sync/store.test.ts src/quotes/allQuotes.test.ts`
Expected: FAIL (`allQuotes is not a function`, module not found).

- [ ] **Step 3: Implement** `allQuotes()` in the store (memo cleared with `quotesMemo`; a quote row counts only if `this.book(book_id)` is live), and `quoteItems` / `matchQuotes` in `allQuotes.ts` using `searchKey` from `../text/keys`.

- [ ] **Step 4: Run to see them pass**

Run: the Step 2 command. Expected: PASS.

- [ ] **Step 5: Commit** — `bash $SP/webgate.sh > $SP/gate.log 2>&1 && bash $SP/commit.sh "feat(web): every quote, newest first, and quote search"`

### Task 2: Web: the picture's layout

**Files:**
- Create: `web/src/quotes/pictureLayout.ts`
- Test: `web/src/quotes/pictureLayout.test.ts`

**Interfaces:**
- Produces:
  ```ts
  export type PictureFont = 'quote' | 'title' | 'author'
  export type Measure = (text: string, font: PictureFont, size: number) => number
  export type PictureLayout = { width: 1080; height: number; quoteSize: number; quoteLines: string[]; titleLines: string[]; authorLines: string[]; top: number }
  export const PICTURE: { /* every number from Global Constraints, named */ }
  export function layoutPicture(text: string, title: string, authors: string, page: number | null, measure: Measure): PictureLayout
  ```
  `top` = y of the first quote line's top, so the content block sits centred between the band and the bottom when the height was raised to 1350.

Algorithm (not determined by the signature): wrap greedily by spaces inside a width of 888 (quote) / 728 (credit), keeping `\n` as forced breaks and splitting a word wider than the line by characters; content height = 28 + 120 + lines·size·1.4 + 64 + max(180, title·38·1.3 + 8 + author·32·1.3) + 96; try sizes 54, 50, … 30 and take the first whose height ≤ 1920 (height = max(that, 1350)); none fits → size 30, height as computed. Credit lines past 2: keep 2 and drop words from the second until `line + '…'` fits. Author line = `authors` plus ` · p. {page}` when page.

- [ ] **Step 1: Write the failing tests** — fake measure `(t, _f, s) => t.length * s * 0.5`:
```ts
it('shortQuoteIsFourByFive')          // 'Amor é fogo que arde sem se ver.' → height 1350, quoteSize 54
it('longerQuoteGrowsBeforeShrinking') // 'abcd '.repeat(100).trim() → quoteSize 54, 1350 < height <= 1920
it('veryLongQuoteShrinks')            // 'abcd '.repeat(400).trim() → quoteSize < 54, height <= 1920
it('atTheFloorItGrowsPastStory')      // measure ×4 wider, 2000 chars → quoteSize 30, height > 1920
it('noWordIsLost')                    // quoteLines.join(' ').split(/\s+/) equals the text's words
it('keepsParagraphBreaks')            // 'One.\nTwo.' → quoteLines ['One.', 'Two.']
it('breaksAWordWiderThanTheLine')     // 'x'.repeat(200) → several lines, each measure(line) <= 888
it('longTitleIsTwoLinesWithEllipsis') // title of 60 words → titleLines.length 2, titleLines[1].endsWith('…')
it('pageGoesInTheAuthorLine')         // ('…', 'A Tale of Two Cities', 'Charles Dickens', 390) → authorLines[0] 'Charles Dickens · p. 390'
```

- [ ] **Step 2: Run to see them fail** — `cd web && npx vitest run src/quotes/pictureLayout.test.ts`. Expected: FAIL, module not found.
- [ ] **Step 3: Implement `layoutPicture`.**
- [ ] **Step 4: Run to see them pass.** Expected: 9 passed.
- [ ] **Step 5: Commit** — gate && `commit.sh "feat(web): quote picture layout"`

### Task 3: Web: drawing, the cover, and sending

**Files:**
- Create: `web/src/quotes/drawPicture.ts`, `web/src/quotes/pictureCover.ts`, `web/src/quotes/sendPicture.ts`
- Test: `web/src/quotes/pictureCover.test.ts`, `web/src/quotes/sendPicture.test.ts`

**Interfaces:**
- Consumes: `layoutPicture`, `PICTURE` (Task 2); `QuoteItem` (Task 1); `coverColorCss` (`covers/coverColor.ts`); `savedPhoto` (`covers/photoCache.ts`); `photoPath`, `signedUrl`, `type CoverSource` (`covers/storage.ts`).
- Produces:
  - `pictureCover(book: Book, source: CoverSource | null, stamp: number): Promise<ImageBitmap | null>` — photo: kept copy, else signed link; `https:` link: `fetch(url, { mode: 'cors', referrerPolicy: 'no-referrer' })`; then `createImageBitmap(blob)`; any failure or no cover → `null`.
  - `drawPicture(item: QuoteItem, cover: ImageBitmap | null): Promise<Blob>` — awaits `document.fonts.load` for `54px 'Literata Variable'` and `italic 700 38px 'Literata Variable'`, measures with `ctx.measureText` (quote/title in `'Literata Variable', Georgia, serif`, author/mark in the site's `--sans` stack), draws paper, band, lines exactly as laid out, cover (or the generated cover: cloth rectangle with the title in `#f7f1e6` serif 20, wrapped inside 104 px), credit, mark; `canvas.toBlob('image/png')`.
  - `quotePicture(item: QuoteItem, source: CoverSource | null, stamp: number): Promise<Blob>` = cover then draw.
  - `pictureFileName(title: string): string` — `title` without `\ / : * ? " < > |`, trimmed, at most 60 chars, `|| 'quote'`, plus `-quote.png`.
  - `sendPicture(file: File, nav?: Navigator): Promise<'shared' | 'cancelled' | 'saved'>` — `canShare({ files: [file] })` true → `share({ files: [file] })` called synchronously in the same tick (no `await` before it); `AbortError` → `'cancelled'`; other errors rethrown; no `canShare`/false → `<a download>` of an object URL → `'saved'`.

- [ ] **Step 1: Write the failing tests**
```ts
// pictureCover.test.ts — stub globalThis.fetch and createImageBitmap
it('aLinkCoverIsFetchedWithCors')     // fetch called with (url, { mode: 'cors', referrerPolicy: 'no-referrer' }); returns the bitmap
it('aCoverThatFailsGivesNull')        // fetch rejects (TypeError, as CORS does) → null
it('noCoverGivesNull')                // coverUrl null → null, fetch not called
it('aPhotoUsesTheKeptCopyFirst')      // savedPhoto mocked → its url fetched; signedUrl not called
// sendPicture.test.ts
it('sendSharesWithoutWaiting')        // nav.share called before the returned promise is awaited (check right after calling sendPicture)
it('cancellingIsNotAnError')          // share rejects DOMException('x','AbortError') → 'cancelled'
it('withoutShareItDownloads')         // nav without canShare → 'saved', an <a download="A Relíquia-quote.png"> was clicked
it('fileNameIsSafe')                  // pictureFileName('AC/DC: Why?') → 'ACDC Why-quote.png'; pictureFileName('///') → 'quote-quote.png'
```
- [ ] **Step 2: Run to see them fail** — `cd web && npx vitest run src/quotes/pictureCover.test.ts src/quotes/sendPicture.test.ts`. Expected: FAIL, modules not found.
- [ ] **Step 3: Implement the three modules.** `drawPicture` has no unit test (jsdom has no canvas); Task 4's real check covers it.
- [ ] **Step 4: Run to see them pass.** Expected: 8 passed.
- [ ] **Step 5: Commit** — gate && `commit.sh "feat(web): draw, cover and send a quote picture"`

### Task 4: Web: the Quotes page

**Files:**
- Create: `web/src/quotes/QuotesPage.tsx`, `web/src/quotes/QuotePreview.tsx`
- Modify: `web/src/App.tsx` (a `QuotesRoute` like `ReleasesRoute` at :296; `quotesRoute` path `/quotes`, `requireSession`, added to `routeTree`; header link `<Link to="/quotes">Quotes</Link>` between "Tidy up" and "Year in books"), `web/src/shell/BottomBar.tsx` (`'/quotes'` in `MORE_PATHS`, a More-sheet link "Quotes" after "Tidy up", the doc comment), `web/src/theme.css` (cloth cards; page count comment), `docs/privacy.html` (one sentence under the quotes item: "A quote shared as a picture is made on your device and goes only where you send it."; date "2 December 2026")
- Test: `web/src/quotes/QuotesPage.test.tsx`, `web/src/phoneShell.test.tsx`

**Interfaces:**
- Consumes: Tasks 1–3.
- Produces: `QuotesPage({ store, onOpen, makePicture = quotePicture, send = sendPicture }: { store: LibraryStore; onOpen: (id: string) => void; makePicture?: (item: QuoteItem, source: CoverSource | null, stamp: number) => Promise<Blob>; send?: (file: File) => Promise<'shared' | 'cancelled' | 'saved'> })`. Cards: `<li>` with the cloth colour as background, `<blockquote>` of the text, a title `<button>` (opens the book), authors and `p. N`, a "Share" button with `aria-describedby` the title. Share → `QuotePreview` (the community `Dialog`, title "Share quote") shows "Making the picture…" then `<img alt="The picture">`; Send enabled only once the picture is ready; "Saved as {file}" / "Couldn't share: {message}" in a `role="status"` line; Close returns focus to the card's Share.

- [ ] **Step 1: Write the failing tests** (store as in `ReleasesPage.test.tsx`; `createQuote` for quotes; `makePicture` resolves `new Blob(['png'])`; stub `URL.createObjectURL`):
```tsx
it('listsQuotesNewestFirstWithTheCount')    // heading 'Quotes · 3'; blockquotes in newest-first order
it('searchShowsMatchesOfAll')               // type 'diafano' → one card, '1 of 3'
it('noMatchSaysSo')                         // 'zzz' → 'No quotes match.'
it('emptySaysHowToAdd')                     // no quotes → the empty copy
it('titleOpensTheBook')                     // click title → onOpen('b1')
it('showMoreAddsSixty')                     // 130 quotes → 60 cards; Show more → 120
it('aNewQuoteShowsUpLive')                  // createQuote after render → appears first
it('shareShowsThePictureThenSends')         // Share → dialog 'Share quote' → img → Send → send called with a File named 'A Relíquia-quote.png'
it('aFailedPictureSaysSo')                   // makePicture rejects Error('boom') → "Couldn't share: boom", Send stays disabled
it('savedSaysTheName')                      // send resolves 'saved' → 'Saved as A Relíquia-quote.png'
it('cancelledSaysNothing')                  // send resolves 'cancelled' → status empty, dialog open
```
In `phoneShell.test.tsx`: `it('moreHoldsQuotes')` — at `/MyBooksNewGeneration/app/quotes` on the phone, the bar's More is `data-current="true"`.
- [ ] **Step 2: Run to see them fail** — `cd web && npx vitest run src/quotes/QuotesPage.test.tsx src/phoneShell.test.tsx`. Expected: FAIL.
- [ ] **Step 3: Implement the page, preview, route, nav, styles, privacy line.**
- [ ] **Step 4: Run to see them pass**, then the gate. Expected: `WEB GATE OK`.
- [ ] **Step 5: Real check** — Vite on 5199 with the excluded harness `web/src/scanPreview.tsx`, a new `?quotes` mode (three quotes: one 1,200 characters; books with an Open Library cover, a Google Books cover, and none); Playwright (Chromium) at 390×844: page renders cloth cards; Share → the preview `img` has `naturalWidth` 1080 and height 1350 for the short quote, between 1350 and 1920 for the long one; the Google Books book shows its generated cover; save the PNGs to `$SP` and look at them. Kill the port after.
- [ ] **Step 6: Commit** — gate && `commit.sh "feat(web): the Quotes page, with a quote shared as a picture"`

### Task 5: Android: every quote, joined and searched

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/data/db/QuoteEntity.kt` (`QuoteDao`), `shared/src/commonMain/kotlin/com/mcosta/mybooks/data/QuoteRepository.kt`, `shared/src/commonTest/kotlin/com/mcosta/mybooks/data/FakeQuoteDao.kt`
- Create: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/quotes/QuotesViewModel.kt`
- Test: `shared/src/commonTest/kotlin/com/mcosta/mybooks/data/QuoteRepositoryTest.kt`, `shared/src/commonTest/kotlin/com/mcosta/mybooks/ui/quotes/QuotesViewModelTest.kt`

**Interfaces:**
- Produces:
  - `@Query("SELECT * FROM quotes WHERE deleted = 0 ORDER BY dateAdded DESC, id DESC") fun observeAll(): Flow<List<QuoteEntity>>` (reaches `SyncingQuoteDao` through its `by raw` delegation).
  - `QuoteRepository.observeAll(): Flow<List<Quote>>`.
  - `data class QuoteItem(val quote: Quote, val book: Book)`; `fun matchQuotes(items: List<QuoteItem>, query: String): List<QuoteItem>` (rule in Global Constraints, `searchKey` from `domain/SearchKey.kt`).
  - `data class QuotesState(val total: Int, val shown: List<QuoteItem>)`; `class QuotesViewModel(quotes: QuoteRepository, books: BookRepository) : ViewModel` with `val query: StateFlow<String>`, `fun setQuery(q: String)`, `val state: StateFlow<QuotesState?>` (null until first data) = `combine(quotes.observeAll(), books.observeBooks(null, ""), query)`; a quote whose book isn't in the list is dropped.

- [ ] **Step 1: Write the failing tests**
```kotlin
@Test fun allQuotesAreNewestFirst()            // QuoteRepositoryTest: clock 100, 300, 200 → texts in 300, 200, 100 order
@Test fun quotesOfDeletedBooksAreHidden()      // QuotesViewModelTest: two books, delete one via BookRepository → its quote leaves state.shown, total drops
@Test fun searchMatchesEveryWordIgnoringAccents() // setQuery("diafano queiros") → the Eça quote only; total unchanged
@Test fun aMissingWordDropsTheQuote()          // setQuery("diafano dickens") → empty shown
```
- [ ] **Step 2: Run to see them fail** — `./gradlew :shared:testAndroidHostTest --tests "*QuoteRepositoryTest*" --tests "*QuotesViewModelTest*"`. Expected: compile failure (`observeAll` unresolved).
- [ ] **Step 3: Implement** DAO query, fake (same order), repository, view model.
- [ ] **Step 4: Run to see them pass.** Expected: BUILD SUCCESSFUL.
- [ ] **Step 5: Commit** — `bash $SP/androidgate.sh && bash $SP/commit.sh "feat(android): every quote with its book, searched"`

### Task 6: Android: the picture's layout

**Files:**
- Create: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/quotes/QuotePictureLayout.kt`
- Test: `shared/src/commonTest/kotlin/com/mcosta/mybooks/ui/quotes/QuotePictureLayoutTest.kt`

**Interfaces:**
- Produces: `enum class PictureFont { QUOTE, TITLE, AUTHOR }`; `fun interface PictureMeasure { fun width(text: String, font: PictureFont, size: Float): Float }`; `object QuotePicture { /* the numbers */ }`; `data class QuotePictureLayout(val height: Int, val quoteSize: Int, val quoteLines: List<String>, val titleLines: List<String>, val authorLines: List<String>, val top: Int)`; `fun layoutQuotePicture(text: String, title: String, authors: String, page: Int?, measure: PictureMeasure): QuotePictureLayout`. Same algorithm as Task 2, word for word.

- [ ] **Step 1: Write the failing tests** — the nine of Task 2 with the same names and the same fake measure (`text.length * size * 0.5f`) and values.
- [ ] **Step 2: Run to see them fail** — `./gradlew :shared:testAndroidHostTest --tests "*QuotePictureLayoutTest*"`. Expected: compile failure.
- [ ] **Step 3: Implement `layoutQuotePicture`.**
- [ ] **Step 4: Run to see them pass.** Expected: BUILD SUCCESSFUL.
- [ ] **Step 5: Commit** — androidgate && `commit.sh "feat(android): quote picture layout"`

### Task 7: Android: the Quotes screen and sharing

**Files:**
- Create: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/quotes/QuotesScreen.kt`, `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/quotes/QuotePictureDrawing.kt`
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/settings/MoreScreen.kt` (row "Quotes" / "Every quote you've saved", `Icons.Filled.FormatQuote`, between Book news and Settings; new parameter `onOpenQuotes: () -> Unit`), `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/MyBooksNavHost.kt` (`Routes.QUOTES = "quotes"`; `screen(Routes.QUOTES) { QuotesScreen(viewModel { QuotesViewModel(container.quotes, container.repository) }, onBack, onOpenBook = { nav.navigate(Routes.book(it)) }) }`; More wiring)
- Test: `androidApp/src/test/kotlin/com/mcosta/mybooks/QuotesUiTest.kt`

**Interfaces:**
- Consumes: Tasks 5, 6; `ImageSharer`, `LocalPlatformServices`, `LocalCoverStore.current.imageModel(url)`, `coverColorArgb(title)`.
- Produces:
  - `suspend fun loadPictureCover(context: PlatformContext, model: String?): Painter?` — Coil `SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(model).build())`; success → `image.asPainter(context)`; otherwise null.
  - `fun drawQuotePicture(layer: GraphicsLayer, item: QuoteItem, layout: QuotePictureLayout, cover: Painter?, measurer: TextMeasurer, density: Density)` — `layer.record(density, LayoutDirection.Ltr, IntSize(1080, layout.height)) { … }`, every size in px (`TextStyle(fontSize = (px / density.fontScale / density.density).sp)` or equivalent so 54 px is 54 px); each laid-out line measured with `softWrap = false, maxLines = 1` and drawn with `drawText`; no cover → cloth rectangle with the title.
  - `QuotesScreen(viewModel: QuotesViewModel, onBack: () -> Unit, onOpenBook: (Long) -> Unit)` — top bar "Quotes · {n}", search field, `LazyColumn` of cloth cards (title clickable → `onOpenBook(book.id)`); "Share" only when `imageSharer != null`; Share → `ModalBottomSheet` titled "Share quote" showing the bitmap (`layer.toImageBitmap()` after drawing) with "Send" (→ `sharer.share(bitmap, "mybooks-quote")`, failure → snackbar "Couldn't share: …") and "Close".

- [ ] **Step 1: Write the failing test** (Robolectric, real Room as `CoverFromPhotosUiTest.kt`, `@GraphicsMode(GraphicsMode.Mode.NATIVE)`, a recording `ImageSharer`):
```kotlin
@Test fun listsQuotesNewestFirstAndSearches()   // 'Quotes · 2'; typing 'diafano' leaves one card
@Test fun titleOpensTheBook()                    // click title → onOpenBook(id)
@Test fun shareSendsA1080WidePicture()           // Share → 'Share quote' → Send → sharer got a bitmap with width 1080, height 1350
@Test fun noSharerNoShareButton()                // PlatformServices without imageSharer → no 'Share'
```
- [ ] **Step 2: Run to see it fail** — `./gradlew :androidApp:testDebugUnitTest --tests "*QuotesUiTest*"`. Expected: compile failure.
- [ ] **Step 3: Implement** the drawing, the screen, More and the route.
- [ ] **Step 4: Run to see it pass**, then the Android gate. Expected: `ANDROID GATE OK`.
- [ ] **Step 5: Commit** — androidgate && `commit.sh "feat(android): the Quotes screen, with a quote shared as a picture"`
- [ ] **Step 6: Phone check (only with the user's OK):** back up the DB, install the debug build, open More → Quotes, share one short and one long quote; look at the pictures.
