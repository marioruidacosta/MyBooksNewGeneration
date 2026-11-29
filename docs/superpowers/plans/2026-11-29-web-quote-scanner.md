# Quote Scanner on the Website Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** On a book's page, Quotes → **From a photo**: take a photo of a page, tap the first and last words of the passage, and the passage lands in the New quote box with the page filled in.

**Architecture:** Pure text helpers (`web/src/quotes/pageText.ts`: tidy, passage between two words, nearest word to a tap) under unit tests; a `PhotoQuote` component that shows the photo with one transparent button per word; `QuoteList` gains the button, a hidden camera/file input and a `PageReader` (tesseract.js words with boxes, Portuguese + English), injected so tests use a fake.

**Tech Stack:** React 18 + TypeScript, Vite, Vitest + Testing Library, tesseract.js 5.1.1 (already a dependency).

**Spec:** `docs/superpowers/specs/2026-11-29-web-quote-scanner-design.md`

## Global Constraints

- The photo is used only to read the text: never stored, uploaded or synced; nothing is saved until the reader presses **Add quote**.
- Reading in Portuguese and English: `createWorker(['por', 'eng'], 1)`, as `coverText` in `web/src/scan/camera.ts`. tesseract.js is loaded with a dynamic `import()` only when a photo is read.
- Free only; no new dependency.
- Button and message copy: **From a photo**, **Reading the page…**, **Use this**, **Whole page**, **Retake**, "Tap the first and last words of the quote.", "No text found in the photo", "Couldn't read the page (<reason>)".
- The quote text is cut to `MAX_QUOTE_TEXT` (5000); the page is the book's `currentPage` (empty when null). Both stay editable before Add quote.
- Tidy as Android's `tidyPageText` (`shared/src/commonMain/kotlin/com/mcosta/mybooks/domain/Quote.kt`): join lines broken by the page width, rejoin a word hyphenated across lines (only before a lowercase letter), keep paragraphs (blank lines).
- Works on the iPhone's installed website (Safari) and on a computer.

## Review Focus

- Taps in reverse order (last word first): the passage is still from the earlier word to the later one — Task 1 test `aPassageTappedBackwardsIsTheSame`.
- A tap between words or in a margin picks the nearest word, never nothing or a crash — Task 1 test `aTapBesideTheWordsPicksTheNearest`.
- Two columns or lines read out of order by tesseract: the passage follows the reader's order of words as read (word index), so what is highlighted is exactly what is copied — Task 2 test `theHighlightIsExactlyWhatIsCopied`.
- A photo with no text, or the reader failing (offline the first time: the language data can't download): a clear message, the quote box untouched — Task 3 tests `aPhotoWithNoTextSaysSo` and `aFailingReaderSaysWhy`.
- Retaking or cancelling the file picker leaves no half state (no stale photo, the Add quote form as it was) — Task 3 test `retakeOpensTheCameraAgainAndKeepsTheForm`.

---

### Task 1: Text from the words of a page

**Files:**
- Create: `web/src/quotes/pageText.ts`
- Test: `web/src/quotes/pageText.test.ts`

**Interfaces:**
- Produces:
  - `export type PageWord = { text: string; box: { x0: number; y0: number; x1: number; y1: number }; line: number; paragraph: number }` — `line` and `paragraph` are running indexes over the page (a new paragraph is a new line too); words are in reading order.
  - `export function tidyPageText(text: string): string`
  - `export function passage(words: PageWord[], from: number, to: number): string` — the words with index between `from` and `to` (either order, inclusive), joined with a space within a line, `\n` between lines, `\n\n` between paragraphs, then `tidyPageText`.
  - `export function nearestWord(words: PageWord[], x: number, y: number): number` — the index of the word whose box contains the point, else the one with the smallest distance from the point to its box; `-1` only for an empty list.

- [ ] **Step 1: Write the failing tests** — port Android's four cases and add the word cases:

```ts
it('linesBrokenByThePageAreJoined', () => {
  expect(tidyPageText('Era uma vez um rei que fez\npromessa de levantar um\n  convento em Mafra.\n'))
    .toBe('Era uma vez um rei que fez promessa de levantar um convento em Mafra.')
})
it('paragraphsAreKept', () => {
  expect(tidyPageText('First paragraph\nhere.\n\n\nSecond\none.')).toBe('First paragraph here.\n\nSecond one.')
})
it('aWordHyphenatedAcrossLinesIsPutBackTogether', () => {
  expect(tidyPageText('the construc-\ntion of the convent')).toBe('the construction of the convent')
  expect(tidyPageText('Lisboa-\nMafra and so -\non')).toBe('Lisboa- Mafra and so - on')
})
it('windowsLineEndsAndBlankTextAreHandled', () => {
  expect(tidyPageText('one\r\ntwo')).toBe('one two')
  expect(tidyPageText(' \n \n')).toBe('')
})
// words(): a helper in the test building PageWords from lines like [['o', 'rei'], ['construc-', 'tion'], [], ['Fim.']]
// (an empty line starts a new paragraph), with boxes 40 wide and 20 high, 10 apart, one line every 30.
it('aPassageIsTheWordsBetweenTheTwoTapped', () => { /* from index of 'rei' to 'tion' → 'rei construction' */ })
it('aPassageTappedBackwardsIsTheSame', () => { /* passage(w, 3, 1) === passage(w, 1, 3) */ })
it('aPassageAcrossParagraphsKeepsTheBreak', () => { /* from 'tion' to 'Fim.' → 'tion\n\nFim.' */ })
it('aTapOnAWordPicksIt', () => { /* a point inside the box of 'rei' → its index */ })
it('aTapBesideTheWordsPicksTheNearest', () => {
  /* a point right of the last word on a line → that word; a point far below everything → the last word; [] → -1 */
})
```

- [ ] **Step 2: Run them to see them fail**

Run: `cd web && npx vitest run src/quotes/pageText.test.ts`
Expected: FAIL — cannot resolve `./pageText`.

- [ ] **Step 3: Implement `web/src/quotes/pageText.ts`** with the interfaces above; `tidyPageText` follows the Kotlin function line for line (split on blank-line runs, trim lines, the hyphen rule only when the joined text ends with a letter + `-` and the next line starts lowercase).

- [ ] **Step 4: Run them to see them pass**

Run: `cd web && npx vitest run src/quotes/pageText.test.ts`
Expected: 9 tests pass.

- [ ] **Step 5: Commit**

```bash
git add web/src/quotes/pageText.ts web/src/quotes/pageText.test.ts
git commit -m "Website: the text of a passage from a page's words"
```

### Task 2: Marking the passage on the photo

**Files:**
- Create: `web/src/quotes/PhotoQuote.tsx`
- Modify: `web/src/theme.css` (photo, word boxes, highlight)
- Test: `web/src/quotes/PhotoQuote.test.tsx`

**Interfaces:**
- Consumes: `PageWord`, `passage` (Task 1).
- Produces: `export function PhotoQuote(props: { photo: Blob; words: PageWord[]; size: { width: number; height: number }; onUse: (text: string) => void; onRetake: () => void }): JSX.Element`
  - Shows the photo (`URL.createObjectURL`, revoked on unmount) scaled to the page width, with one `<button type="button" className="photo-word">` per word, absolutely placed by its box as percentages of `size`, `aria-label` = the word's text, `aria-pressed` = whether it is in the marked passage.
  - Taps: first tap marks one word; the second marks the passage between them; a third starts again from the tapped word.
  - The hint "Tap the first and last words of the quote."; **Use this** (disabled until a word is marked; calls `onUse(passage(words, first, last ?? first))`), **Whole page** (`onUse(passage(words, 0, words.length - 1))`), **Retake** (`onRetake()`).

- [ ] **Step 1: Write the failing tests** (`PhotoQuote.test.tsx`; build words as in Task 1's helper; stub `URL.createObjectURL`/`revokeObjectURL` with `vi.fn`)

```tsx
it('twoTapsMarkThePassageAndUseThisSendsIt', async () => {
  // words 'o rei | construc- tion'; click buttons 'rei' then 'tion'
  // → 'rei', 'construc-', 'tion' have aria-pressed="true", 'o' false; Use this → onUse('rei construction')
})
it('aThirdTapStartsAgain', async () => { /* rei, tion, then o → only 'o' pressed; Use this → onUse('o') */ })
it('theHighlightIsExactlyWhatIsCopied', async () => {
  // words whose boxes are out of visual order (second line's box above the first's): tap index 0 then index 2
  // → the pressed buttons are exactly indexes 0..2, and onUse gets those three words' text
})
it('wholePageTakesAllTheText', async () => { /* Whole page → onUse(passage(words, 0, last)) without any tap */ })
it('useThisWaitsForAWord', () => { /* Use this is disabled before any tap */ })
it('retakeAsksForAnotherPhoto', async () => { /* Retake → onRetake called once */ })
```

- [ ] **Step 2: Run them to see them fail**

Run: `cd web && npx vitest run src/quotes/PhotoQuote.test.tsx`
Expected: FAIL — cannot resolve `./PhotoQuote`.

- [ ] **Step 3: Implement `PhotoQuote.tsx` and its CSS** (`.photo-quote` relative box; `.photo-word` absolute, transparent, no border, `min-width`/`min-height` 0; `[aria-pressed='true']` a translucent accent background using the theme's `--teal` / `--teal-soft` so every look shows it).

- [ ] **Step 4: Run them to see them pass**

Run: `cd web && npx vitest run src/quotes/PhotoQuote.test.tsx`
Expected: 6 tests pass.

- [ ] **Step 5: Commit**

```bash
git add web/src/quotes/PhotoQuote.tsx web/src/quotes/PhotoQuote.test.tsx web/src/theme.css
git commit -m "Website: mark a quote's first and last words on the photo"
```

### Task 3: From a photo, in Quotes

**Files:**
- Create: `web/src/quotes/pageReader.ts`
- Modify: `web/src/book/QuoteList.tsx`, `web/src/book/BookPage.tsx:394`, `web/src/theme.css`
- Test: `web/src/book/QuoteList.test.tsx` (create if absent; else add to it)

**Interfaces:**
- Consumes: `PageWord` (Task 1), `PhotoQuote` (Task 2).
- Produces:
  - `export type PageReader = { read(image: Blob): Promise<{ words: PageWord[]; size: { width: number; height: number } }>; close(): Promise<void> }`
  - `export async function browserPageReader(): Promise<PageReader>` — dynamic `import('tesseract.js')`, `createWorker(['por', 'eng'], 1)`; `read` recognises the blob and walks `data.paragraphs → lines → words`, numbering lines and paragraphs; `size` from the image's natural size (`createImageBitmap(image)`).
  - `QuoteList` props gain `currentPage?: number | null` and `pageReader?: () => Promise<PageReader>` (default `browserPageReader`; the worker is created on first use and closed on unmount).

- [ ] **Step 1: Write the failing tests** (`QuoteList.test.tsx`, with an opened `LibraryStore` as the other book tests do, and a fake `pageReader` returning fixed words)

```tsx
it('aPhotoBecomesTheNewQuoteWithThePage', async () => {
  // render <QuoteList store bookId currentPage={42} pageReader={fake} />
  // upload a File to the input labelled 'From a photo' (user.upload)
  // → 'Reading the page…' then the photo view; click words 'rei' and 'tion'; Use this
  // → textbox 'New quote' has 'rei construction', 'Quote page' has 42, the photo view is gone,
  //   and store.quotes(bookId) is still empty (nothing saved before Add quote)
  // → Add quote saves it with page 42
})
it('wholePageFillsTheBoxToo', async () => { /* Whole page → New quote holds all the text, cut to 5000 when longer */ })
it('aPhotoWithNoTextSaysSo', async () => { /* fake returns no words → 'No text found in the photo'; New quote stays as it was */ })
it('aFailingReaderSaysWhy', async () => { /* fake rejects new Error('offline') → "Couldn't read the page (offline)" */ })
it('retakeOpensTheCameraAgainAndKeepsTheForm', async () => {
  // type 'draft' in New quote; upload; Retake → the photo view is gone, New quote still 'draft',
  // and the file input was clicked again (spy on HTMLInputElement.prototype.click)
})
it('theInputAsksForTheCamera', () => {
  // the file input has accept="image/*" and capture="environment"
})
```

- [ ] **Step 2: Run them to see them fail**

Run: `cd web && npx vitest run src/book/QuoteList.test.tsx`
Expected: FAIL — no 'From a photo' input / `pageReader` prop unknown.

- [ ] **Step 3: Implement**
  - `pageReader.ts` as in Interfaces (not unit-tested: it is tesseract itself; checked in Step 5).
  - `QuoteList`: under the New quote form, a `<label className="button">From a photo<input type="file" accept="image/*" capture="environment" hidden …></label>` (the label carries the accessible name); on a file: show **Reading the page…**, read it, then show `PhotoQuote` (or the message). `onUse(text)` → `setText(text.slice(0, MAX_QUOTE_TEXT))`, `setPage(currentPage == null ? '' : String(currentPage))`, close the photo view. `onRetake` → close it and click the input again. Reset the input's value after each pick so the same photo can be picked twice.
  - `BookPage.tsx:394`: `<QuoteList store={store} bookId={id} currentPage={book.currentPage} />`.

- [ ] **Step 4: Run them to see them pass, then the whole web gate**

Run: `cd web && npx vitest run src/book/QuoteList.test.tsx`
Expected: 6 pass.
Run: `cd web && npx tsc -b && npm run lint && npm test -- --run && npm run check:reproducible && npm run build`
Expected: all pass; lint 0 errors (17 warnings exist before this work).

- [ ] **Step 5: Check it for real at phone size**

With the scratch preview harness (`web/scan-preview.html`, git-excluded) rendering `<QuoteList>` for a sample book, and Playwright at 390×844: upload a photo of a printed page (render a paragraph of Portuguese text to a PNG with node-canvas or a screenshot of a text page), wait for the words, tap two words, Use this. Expected: New quote holds the passage, correctly accented; screenshot the photo view with the highlight.

- [ ] **Step 6: Commit**

```bash
git add web/src/quotes/pageReader.ts web/src/book/QuoteList.tsx web/src/book/QuoteList.test.tsx web/src/book/BookPage.tsx web/src/theme.css
git commit -m "Website: Quotes from a photo of the page"
```
