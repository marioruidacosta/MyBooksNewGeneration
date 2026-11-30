# Ebooks on the Website (Read on the iPhone) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** In the installed app on the iPhone, add an EPUB to a book and read it (pages, contents, text size, page colours, bookmarks, highlights as quotes), all kept on the iPhone; in a browser tab, Read is shown disabled.

**Architecture:** foliate-js is vendored (EPUB only) behind a small `EbookView` adapter, so the reader page is tested in jsdom with a fake view and checked for real in Chromium. Every page of a book passes through `sanitizeSection` (scripts and handlers removed, a no-scripts/no-network Content-Security-Policy stamped in). Files, places, bookmarks and highlight places live in an `idb` database per account (`mybooks-ebooks-<owner>`), never synced.

**Tech Stack:** React 18 + TypeScript, TanStack Router, Vite, Vitest + Testing Library + fake-indexeddb, `idb` (already a dependency), foliate-js (vendored, MIT), Playwright (scratch checks).

**Spec:** `docs/superpowers/specs/2026-11-29-web-ebooks-design.md`

## Global Constraints

- EPUB only (`.epub`, `application/epub+zip`). No PDF, MOBI, FB2 or comics: their loaders are cut from the vendored copy.
- foliate-js vendored from `https://github.com/johnfactotum/foliate-js` at commit `78914aef4466eb960965702401634c2cb348e9b1`, with its MIT `LICENSE`, under `web/src/vendor/foliate-js/`; every local change listed in its `VENDORED.md`.
- An EPUB is untrusted: its scripts never run and it reaches neither the app's storage nor the network (foliate-js's README: WebKit forces `allow-scripts` on the iframe, so content must be cleaned and CSP-locked).
- Local only: the file, the place in it, bookmarks and highlight places stay on the device (IndexedDB `mybooks-ebooks-<owner>`); nothing is written to the synced `ebooks` or `bookmarks` tables. Stored as bytes, not Blobs (some Safari versions can't store a Blob), as `covers/photoCache.ts` does.
- Syncs (the spec's calls): a highlight is saved as a quote of the book (`store.createQuote`, `position: null`, `page: null`); the book's `progress_percent` follows the reader (whole percent); opening a book doesn't change its status.
- Reading and Add ebook only in the installed app (`display-mode: standalone` or `navigator.standalone`). In a browser tab, when the book has a phone ebook line: a disabled **Read** and "Read it in the MyBooks app on your phone".
- `navigator.storage.persist()` is asked once when the first ebook is added; a refusal changes nothing.
- The reader's code loads only when a book is opened (dynamic import); it is precached like the rest of the app (`workbox.ts` `**/*.js`).
- Copy: section title **Ebook**; buttons **Add ebook**, **Read**, **Replace**, **Remove**; line "file.epub · 1.2 MB"; reader controls **Contents**, **Bookmarks**, **Add bookmark**, **Highlight**, **Remove highlight**, **A−**, **A+**, page colours **Light** / **Sepia** / **Dark**, **Close**.

## Review Focus

- An EPUB with `<script>`, `onload=` handlers, `javascript:` links or remote images: nothing runs, nothing is fetched — Task 1 tests on `sanitizeSection` and Task 6's scripted-EPUB check.
- A file that isn't a valid EPUB (renamed PDF, truncated download): a clear message, nothing stored, the book page unchanged — Task 3 test `aBrokenFileIsRefusedAndNothingIsKept` and Task 4 test `aBookThatWontOpenSaysSo`.
- A book deleted on another device: its local file and data go when the app next sees the library without it — Task 2 test `pruneLetsGoOfBooksThatAreGone`, Task 3 test `aDeletedBookLosesItsEbook`.
- Progress writes: turning pages must not flood the sync queue — only whole-percent changes are written — Task 4 test `progressIsWrittenOnlyWhenTheWholePercentChanges`.
- Storage refused or full when adding a large EPUB: a clear message, no half record — Task 2 test `aFailedSaveLeavesNoRecord`.

---

### Task 1: foliate-js, EPUB only, and every page cleaned

**Files:**
- Create: `web/src/vendor/foliate-js/` (from the pinned commit: `view.js`, `paginator.js`, `epub.js`, `epubcfi.js`, `overlayer.js`, `progress.js`, `text-walker.js`, `vendor/zip.js`, `LICENSE`, and `VENDORED.md`)
- Create: `web/src/vendor/foliate-js/index.d.ts` (types for what the app uses)
- Create: `web/src/ebooks/sanitize.ts`; Test: `web/src/ebooks/sanitize.test.ts`
- Modify: `web/eslint.config.js` (ignore `src/vendor/**`), `web/tsconfig.app.json` only if the `.d.ts` needs it

**Interfaces:**
- Produces:
  - `export function sanitizeSection(data: string, type: string): string` — for `application/xhtml+xml` and `text/html`: parse (`DOMParser`), remove every `script`, every `on*` attribute, every `href`/`src`/`xlink:href` starting with `javascript:`, then put `<meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src blob: data:; style-src blob: 'unsafe-inline'; font-src blob: data:; media-src blob:">` as the first child of `<head>` (creating `<head>` if absent) and serialize back in the same flavour (XML serializer for XHTML). For `image/svg+xml`: remove `script` and `on*` only. Any other type: unchanged. Unparsable markup: returns `''` (the page shows empty rather than running).
  - `web/src/vendor/foliate-js/view.js` defines `<foliate-view>`; `index.d.ts` declares the `View` element's `open(file: File): Promise<void>`, `goTo(target: string | number): Promise<unknown>`, `goToFraction(f: number): Promise<void>`, `next()`, `prev()`, `addAnnotation({ value }: { value: string }): Promise<unknown>`, `deleteAnnotation({ value }): Promise<unknown>`, `getCFI(index: number, range: Range): string`, `book: { toc?: TocItem[]; transformTarget?: EventTarget }`, `renderer: { setStyles?(css: string): void }`, `lastLocation`, and events `relocate` (`detail: { fraction: number; cfi: string; tocItem?: { label: string } }`), `load` (`detail: { doc: Document; index: number }`), `draw-annotation`.

- [ ] **Step 1: Vendor the files**: copy them from the pinned commit; in `view.js`'s `makeBook`, keep only the EPUB branch (zip → `EPUB`), throwing `UnsupportedTypeError` for everything else; delete the PDF/MOBI/FB2/CBZ imports. Write `VENDORED.md`: source URL, commit, the files kept, and this cut.

- [ ] **Step 2: Write the failing tests** (`sanitize.test.ts`)

```ts
const xhtml = (body: string, head = '<title>t</title>') =>
  `<?xml version="1.0"?><html xmlns="http://www.w3.org/1999/xhtml"><head>${head}</head><body>${body}</body></html>`
it('scriptsAndHandlersAreRemoved', () => {
  const out = sanitizeSection(xhtml('<p onclick="x()">Olá</p><script>steal()</script>', '<script src="a.js"/>'), 'application/xhtml+xml')
  expect(out).not.toMatch(/script|onclick|steal/i)
  expect(out).toContain('Olá')
})
it('javascriptLinksAreRemoved', () => { /* <a href="javascript:x()">l</a> → no 'javascript:'; the text 'l' stays */ })
it('everyPageForbidsScriptsAndTheNetwork', () => {
  const doc = new DOMParser().parseFromString(sanitizeSection(xhtml('<p>a</p>'), 'application/xhtml+xml'), 'application/xhtml+xml')
  const meta = doc.head.firstElementChild
  expect(meta?.getAttribute('http-equiv')).toBe('Content-Security-Policy')
  expect(meta?.getAttribute('content')).toContain("default-src 'none'")
})
it('aPageWithoutAHeadGetsOne', () => { /* xhtml with no <head> → head with the meta first */ })
it('svgLosesItsScripts', () => { /* <svg><script/><rect onload="x()"/></svg> as image/svg+xml → no script, no onload */ })
it('stylesAndOtherFilesAreUntouched', () => { expect(sanitizeSection('p{color:red}', 'text/css')).toBe('p{color:red}') })
it('brokenMarkupShowsNothing', () => { expect(sanitizeSection('<html><body><p>', 'application/xhtml+xml')).toBe('') })
```

- [ ] **Step 3: Run them to see them fail** — `cd web && npx vitest run src/ebooks/sanitize.test.ts` → FAIL (no `./sanitize`).

- [ ] **Step 4: Implement `sanitize.ts`** and the `.d.ts`; add `src/vendor/**` to eslint's ignores.

- [ ] **Step 5: Run the tests, then `npx tsc -b && npm run lint && npm run build`** — 7 pass; tsc clean; lint 0 errors; the build has no foliate code in the entry chunk (it is only imported dynamically from Task 4 on, so here it is simply not referenced yet).

- [ ] **Step 6: Commit** — `git add web/src/vendor web/src/ebooks/sanitize.ts web/src/ebooks/sanitize.test.ts web/eslint.config.js` → "Website: foliate-js (EPUB only) and cleaned book pages".

### Task 2: The ebook shelf on the device

**Files:**
- Create: `web/src/ebooks/shelf.ts`; Test: `web/src/ebooks/shelf.test.ts`
- Modify: `web/src/sync/store.ts:97` (`owner` becomes `readonly owner: string`, public)

**Interfaces:**
- Produces (`shelf.ts`):
  - `export type EbookInfo = { bookId: string; name: string; size: number; addedAt: number }`
  - `export type Bookmark = { id: string; bookId: string; cfi: string; label: string; at: number }`
  - `export type Place = { cfi: string; fraction: number }`
  - `export async function openShelf(owner: string): Promise<EbookShelf | null>` (null when IndexedDB can't open, as `photoCache.ts`); one shared database per owner, `mybooks-ebooks-<owner>`, stores `files` (keyPath `bookId`; `{ ...EbookInfo, type, bytes: ArrayBuffer }`), `places` (keyPath `bookId`), `bookmarks` (keyPath `id`, index `bookId`), `highlights` (keyPath `quoteId`; `{ quoteId, bookId, cfi }`).
  - `class EbookShelf` with `info(bookId): Promise<EbookInfo | null>`, `all(): Promise<EbookInfo[]>`, `put(bookId: string, file: File): Promise<void>` (one transaction; on failure nothing is kept), `file(bookId): Promise<File | null>`, `remove(bookId): Promise<void>` (file, place, bookmarks, highlights), `place(bookId): Promise<Place | null>`, `setPlace(bookId, place: Place): Promise<void>`, `bookmarks(bookId): Promise<Bookmark[]>` (oldest first), `addBookmark(b: Bookmark)`, `removeBookmark(id)`, `highlights(bookId): Promise<{ quoteId: string; cfi: string }[]>`, `addHighlight(bookId, quoteId, cfi)`, `removeHighlight(quoteId)`, `prune(liveBookIds: Set<string>): Promise<void>` (removes every book not in the set).
  - `export async function keepStorage(): Promise<void>` — `navigator.storage?.persist?.()` once per session, errors swallowed.

- [ ] **Step 1: Write the failing tests** (`shelf.test.ts`, `fake-indexeddb/auto`, a fresh `IDBFactory` per test)

```ts
it('anEbookIsKeptAndReadBack', async () => { /* put('b1', new File([bytes], 'Ensaio.epub', {type})) → info has name 'Ensaio.epub', size; file('b1') has the same bytes and name */ })
it('replacingKeepsOneFile', async () => { /* put twice → all() has one entry with the second name */ })
it('removeLetsGoOfEverythingAboutTheBook', async () => { /* place, bookmark, highlight, file for b1; remove('b1') → all null/empty; b2's data untouched */ })
it('placesAndBookmarksAreKeptPerBook', async () => { /* setPlace + 2 bookmarks for b1, 1 for b2 → bookmarks('b1') has 2 oldest first */ })
it('pruneLetsGoOfBooksThatAreGone', async () => { /* b1, b2 kept; prune(new Set(['b2'])) → info('b1') null, info('b2') kept */ })
it('aFailedSaveLeavesNoRecord', async () => { /* a File whose arrayBuffer() rejects → put rejects; info('b1') null */ })
it('eachAccountHasItsOwnShelf', async () => { /* put on openShelf('u1'); openShelf('u2').info('b1') → null */ })
```

- [ ] **Step 2: Run them to see them fail** — `npx vitest run src/ebooks/shelf.test.ts` → FAIL (no `./shelf`).
- [ ] **Step 3: Implement `shelf.ts`** (read the file's bytes before opening the write transaction; `idb` `openDB(..., 1, { upgrade })`) and make `store.owner` public.
- [ ] **Step 4: Run them to see them pass** — 7 pass.
- [ ] **Step 5: Commit** — "Website: an ebook shelf kept on the device".

### Task 3: The Ebook section of a book's page

**Files:**
- Create: `web/src/pwa/installed.ts` (`export function isInstalled(): boolean`, the check moved out of `InstallHint.tsx`, which then uses it); `web/src/ebooks/EbookSection.tsx`; Test: `web/src/ebooks/EbookSection.test.tsx`
- Modify: `web/src/book/BookPage.tsx:433-440` (the "Ebook on a phone" section becomes `<EbookSection …/>`), `web/src/App.tsx` (Shell: prune on library changes when installed), `web/src/theme.css`

**Interfaces:**
- Consumes: `openShelf`, `EbookShelf`, `keepStorage` (Task 2).
- Produces: `export function EbookSection(props: { store: LibraryStore; bookId: string; installed: boolean; shelf: Promise<EbookShelf | null>; onRead: () => void }): JSX.Element | null` — with `installed`: the iPhone's ebook ("file.epub · 1.2 MB", **Read**, **Replace**, **Remove**) or **Add ebook** (hidden `<input type="file" accept=".epub,application/epub+zip" aria-label="Add ebook">`, as the quote photo input); the phone's synced line, when there is one, stays as a hint ("On a phone: …"). Without `installed`: only when the phone has an ebook line — the line, a disabled **Read** and "Read it in the MyBooks app on your phone"; otherwise nothing.
- Produces: `export function useEbookPruning(store: LibraryStore, installed: boolean): void` (in `EbookSection.tsx`) — after the library loads and on each change, `shelf.prune(new Set(live book ids))`.

- [ ] **Step 1: Write the failing tests** (`EbookSection.test.tsx`; a real `LibraryStore` as the book tests; the shelf from Task 2 on fake-indexeddb)

```tsx
it('inTheAppAnEbookIsAddedAndShown', async () => { /* installed; upload Ensaio.epub (valid zip bytes starting 'PK') → 'Ensaio.epub · 1.2 MB'-style line, Read/Replace/Remove; shelf.info has it */ })
it('readOpensTheReader', async () => { /* Read → onRead called */ })
it('removeTakesTheEbookOffThisDevice', async () => { /* Remove → Add ebook again; shelf.info null */ })
it('aBrokenFileIsRefusedAndNothingIsKept', async () => { /* bytes not starting 'PK' → "That file isn't an EPUB." alert; shelf.all() empty */ })
it('inABrowserReadIsDisabledWithAHint', () => { /* not installed; book has a synced ebook row → Read disabled, hint text; no Add ebook */ })
it('inABrowserWithoutAPhoneEbookThereIsNoSection', () => { /* not installed, no row → region 'Ebook' absent */ })
it('aDeletedBookLosesItsEbook', async () => { /* installed; useEbookPruning in a harness; ebook for b1; store.remove('books','b1') → shelf.info('b1') null */ })
it('theFirstEbookAsksToKeepTheStorage', async () => { /* navigator.storage.persist spy called once after the first add */ })
```

- [ ] **Step 2: Run them to see them fail.**
- [ ] **Step 3: Implement** (a file is accepted when its first two bytes are `PK`; the size line uses the existing size formatter if there is one, else `x.y MB`/`n KB`), wire `BookPage` and the Shell hook.
- [ ] **Step 4: Run them, then `npx vitest run src/book`** (BookPage's "Ebook on a phone" tests are updated to the new copy where they assert it; record each change in the commit message).
- [ ] **Step 5: Commit** — "Website: the Ebook section (add, read, replace, remove on the iPhone)".

### Task 4: The reader: pages, contents, text size, colours, place and progress

**Files:**
- Create: `web/src/ebooks/view.ts` (the `EbookView` interface + `foliateView(host: HTMLElement): Promise<EbookView>`, the only importer of the vendored code, via `import()`), `web/src/ebooks/ReaderPage.tsx`; Test: `web/src/ebooks/ReaderPage.test.tsx`
- Modify: `web/src/App.tsx` (route `/book/$id/read`, `requireSession`, component `ReaderRoute`), `web/src/theme.css`

**Interfaces:**
- Consumes: `sanitizeSection` (Task 1), `EbookShelf` (Task 2), the route from Task 3's `onRead`.
- Produces:
  - `export type Relocation = { cfi: string; fraction: number; chapter: string | null }`
  - `export type EbookView = { open(file: File, at: string | null): Promise<void>; next(): Promise<void>; prev(): Promise<void>; goTo(target: string): Promise<void>; toc(): { label: string; href: string }[]; setLook(look: { size: number; colors: 'light' | 'sepia' | 'dark' }): void; onRelocate(fn: (r: Relocation) => void): void; onSelect(fn: (s: { text: string; cfi: string } | null) => void): void; mark(cfi: string): Promise<void>; unmark(cfi: string): Promise<void>; onTapMark(fn: (cfi: string) => void): void; close(): void }` (`onTapMark` from foliate's `show-annotation` event) — `foliateView` creates `<foliate-view>`, runs every section through `sanitizeSection` via `book.transformTarget`'s `data` event, maps `relocate`, and reports selections from each loaded document's `selectionchange` (cfi via `view.getCFI(index, range)`).
  - `export function ReaderPage(props: { store: LibraryStore; bookId: string; shelf: Promise<EbookShelf | null>; makeView?: (host: HTMLElement) => Promise<EbookView>; onClose: () => void }): JSX.Element` (default `makeView = foliateView`)

- [ ] **Step 1: Write the failing tests** (`ReaderPage.test.tsx`, with a fake `EbookView` recording calls and letting the test fire relocations/selections; the shelf on fake-indexeddb)

```tsx
it('opensWhereItWasLastClosed', async () => { /* shelf place {cfi:'epubcfi(/6/4)'} → view.open(file, 'epubcfi(/6/4)') */ })
it('aFirstOpenStartsAtTheBeginning', async () => { /* no place → open(file, null) */ })
it('tappingTheEdgesTurnsPages', async () => { /* buttons 'Next page' / 'Previous page' → next/prev */ })
it('whereYouAreIsShownAndKept', async () => { /* fire relocate {fraction: 0.42, chapter: 'II'} → text 'II · 42%'; shelf place saved */ })
it('progressIsWrittenOnlyWhenTheWholePercentChanges', async () => { /* relocate 0.421, 0.424, 0.43 → book progress_percent 42 once then 43 (spy store.edit calls on 'books') */ })
it('openingDoesNotChangeTheStatus', async () => { /* TO_READ book → still TO_READ after open and a relocate */ })
it('contentsGoesToAChapter', async () => { /* Contents → list from toc(); click 'Capítulo II' → goTo(href) */ })
it('textSizeAndPageColoursApply', async () => { /* A+ → setLook size up; Sepia → setLook colors 'sepia'; kept per device (localStorage 'mybooks.reader.look') */ })
it('aBookThatWontOpenSaysSo', async () => { /* open rejects → "This ebook can't be opened" + Close */ })
it('aMissingFileSaysSo', async () => { /* no file on the shelf → "This ebook isn't on this device any more" + Close */ })
```

- [ ] **Step 2: Run them to see them fail.**
- [ ] **Step 3: Implement** `view.ts` and `ReaderPage.tsx` (full-screen; a tap in the middle shows/hides the controls; the edges are the page-turn buttons; colours: light `#fbf7f0`/`#1e1b16`, sepia `#f3e9d2`/`#3a2a1c`, dark `#16130f`/`#eae1d6`, through `renderer.setStyles`), and the route.
- [ ] **Step 4: Run them; then the whole web gate** (`npx tsc -b && npm run lint && npm test -- --run && npm run check:reproducible && npm run build`); check the build: foliate in its own lazy chunk(s), not in the entry.
- [ ] **Step 5: Commit** — "Website: read an ebook on the iPhone".

### Task 5: Bookmarks and highlights

**Files:**
- Modify: `web/src/ebooks/ReaderPage.tsx`, `web/src/theme.css`; Test: `web/src/ebooks/ReaderPage.test.tsx`

**Interfaces:**
- Consumes: `EbookShelf` bookmarks/highlights (Task 2), `EbookView.mark/unmark/onSelect/goTo` (Task 4), `store.createQuote`.

- [ ] **Step 1: Write the failing tests**

```tsx
it('aBookmarkIsAddedListedAndGoneTo', async () => { /* relocate {cfi:'c1', chapter:'II', fraction:0.5}; Add bookmark → Bookmarks lists 'II · 50%'; click it → goTo('c1'); delete → gone (shelf too) */ })
it('aHighlightBecomesAQuote', async () => {
  // fire onSelect({ text: '  a memória é um espelho  ', cfi: 'h1' }); Highlight →
  // store.quotes(bookId) has one { text: 'a memória é um espelho', page: null, position: null };
  // shelf.highlights has { quoteId, cfi: 'h1' }; view.mark('h1') called
})
it('highlightsAreShownWhenTheBookIsReopened', async () => { /* shelf highlight 'h1' → after open, view.mark('h1') */ })
it('aLongSelectionIsCutToTheQuoteLimit', async () => { /* 6000 chars → quote text length 5000 */ })
it('aHighlightWhoseQuoteIsGoneIsNotShown', async () => { /* shelf highlight for a deleted quote → no mark; the shelf row removed */ })
it('removingAHighlightKeepsTheQuote', async () => {
  // a highlight 'h1' shown; the view reports a tap on it (onTapMark('h1')) → 'Remove highlight';
  // click it → view.unmark('h1'), shelf.highlights empty, the quote still in store.quotes(bookId)
})
```

- [ ] **Step 2: Run them to see them fail.** **Step 3: Implement.** **Step 4: Run them and the web gate.**
- [ ] **Step 5: Commit** — "Website: bookmarks and highlights in the reader".

### Task 6: Check it for real

- [ ] **Step 1:** Build two EPUB fixtures with a scratch script (fflate, already in the vendored zip? use `zip.js` or a tiny STORE-only writer): `plain.epub` (two chapters, Portuguese text with accents, a table of contents) and `scripted.epub` (a chapter with `<script>parent.localStorage.setItem('pwned','1');fetch('https://example.com/x')</script>`, an `<img src="https://example.com/i.png">` and `<body onload="…">`).
- [ ] **Step 2:** With the scratch preview harness (`web/scan-preview.html`, git-excluded) rendering `EbookSection` + `ReaderPage` with `installed`, and Playwright Chromium at 390×844: add `plain.epub`, Read, turn pages, open Contents, change size and colours, add a bookmark, select text and Highlight, close and reopen (same place, highlight shown). Expected: all work; screenshots of the reader in each page colour.
- [ ] **Step 3:** Same with `scripted.epub`. Expected: `localStorage.getItem('pwned')` is null; no request to `example.com` (Playwright `page.on('request')`); the text shows.
- [ ] **Step 4:** Record the results in the ledger; any defect goes back to its task with a failing test first.
