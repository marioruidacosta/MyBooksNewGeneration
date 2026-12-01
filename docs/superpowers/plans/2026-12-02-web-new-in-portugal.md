# New in Portugal on the Website Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** One page on the website to browse each month's new books in Portugal, with filters, For you, details, and To read / To buy.

**Architecture:** Three small modules under `web/src/releases/`: the files read and checked (`releasesClient.ts`), the pure rules shared with Android (`releases.ts`), and adding a book (`addRelease.ts`). `ReleasesPage` and `ReleaseDialog` sit on top. Lists stay in memory for the visit.

**Tech Stack:** React 18 + TypeScript, TanStack Router, Vitest + Testing Library.

**Spec:** `docs/superpowers/specs/2026-12-02-web-new-in-portugal-design.md`

## Global Constraints

- Base address `https://marioruidacosta.github.io/MyBooks/releases/`; `index.json` and `<YYYY-MM>.json` only. No new dependency, server or database change; nothing in `shared/` changes.
- Genres: Android's 25 keys, order and words (`ReleaseGenre` in `ReleaseModels.kt`); an unknown key is `other`.
- Covers and links only when `https:`; the Library's `http://id.bnportugal.gov.pt/` page is allowed as a link. Covers: `loading="lazy"`, `referrerPolicy="no-referrer"`; links `target="_blank"` `rel="noopener noreferrer"`.
- Copy exactly as in the spec. The page is loaded on demand, as `NewsPage` is. 40 books at a time.
- Nothing written goes over `BOOK_LIMITS`.
- Web gate as before (tsc, lint with 17 known warnings, tests, `check:reproducible`, build). `/verify` before each code commit. Push, PR and merge (which publishes) each need the user's OK.

## Review Focus

- A file that isn't what it should be (HTML error page with 200, null, missing fields, a book without authors or ISBN, a `javascript:` link, duplicated ids): what is good shows, nothing breaks. Task 1.
- Changing month or filters while a month is loading, or leaving the page: the last choice wins, no error after leaving. Task 4.
- Pressing To read twice, or To read in the list and To buy in the dialog: one book. Adding one the library got meanwhile: no second copy. Undo after it was edited or opened elsewhere. Task 3.
- A kept filter that no longer fits (a month gone, a genre with no books, For you with none): everything shows, never an empty page by surprise. Task 4.
- A thousand rows and a slow phone: 40 rows at a time, search doesn't recompute keys on each press. Tasks 2 and 4.

---

### Task 1: The files, read and checked

**Files:**
- Create: `web/src/releases/releasesClient.ts`, `web/src/releases/releasesClient.test.ts`

**Interfaces:**
- Produces: `type ReleaseMonth = { month: string; complete: boolean; total: number }`; `type ReleaseBook = { id: string; isbn: string; title: string; authors: string[]; translators: string[]; publisher: string | null; place: string | null; year: number | null; genre: Genre; link: string | null; cover: string | null }`; `type Genre` and `GENRES: readonly { key: Genre; label: string }[]`; `RELEASES_BASE: string`; `class ReleasesClient { constructor(fetcher?: Fetcher); months(): Promise<ReleaseMonth[]>; books(month: string): Promise<ReleaseBook[]> }` (each file once per client; a failure isn't remembered); `releasesClient()` (one for the visit); `monthLabel(m: ReleaseMonth): string`.

- [ ] **Step 1: Failing tests.** Months newest first, without those whose total is 0, and only `YYYY-MM` names. Books keep their fields; one without id, ISBN or title, or with a repeated id, is left out; text fields of other types become null or empty; unknown genre is `other`; `javascript:`, `http:` and unreadable covers and links become null, the Library's `http:` page stays. `GENRES` has Android's 25 in order. A 404, HTML, `null` or a network failure rejects, and the next call asks again; two calls at once ask once. `monthLabel`: "November 2026", "December 2026 (so far)".
- [ ] **Step 2: Run** `npx vitest run src/releases`. Expected: FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run the web gate.** Expected: PASS. **Commit** `Website: New in Portugal's lists, read and checked`.

### Task 2: Finding, sorting and For you

**Files:**
- Create: `web/src/releases/releases.ts`, `web/src/releases/releases.test.ts`

**Interfaces:**
- Consumes: Task 1's types; `searchKey`, `catalogTitleKey`, `firstAuthorKey`, `authorKey` of `text/keys.ts`.
- Produces: `type ReleaseSort = 'title' | 'author' | 'publisher'`; `publisherName(b: ReleaseBook): string | null` (brackets trimmed, "[s.n.]" is null); `sorted(books: ReleaseBook[], sort: ReleaseSort): ReleaseBook[]`; `searcher(books: ReleaseBook[]): (query: string) => ReleaseBook[]` (keys worked out once); `genreCounts(books: ReleaseBook[]): { key: Genre; label: string; count: number }[]`; `forYou(books: ReleaseBook[], library: Book[]): ReleaseBook[]`; `owned(library: Book[]): (b: ReleaseBook) => Book | undefined`; `storeLinks(isbn: string): { name: string; url: string }[]`.

- [ ] **Step 1: Failing tests**, with Android's results: title order ignores case, accents, leading punctuation and o/a/os/as/um/uma/the/an; author by surname, none last; publisher, none last; ties by title. Search: every word, in title, authors, translators or publisher, "saramago  ENSAIO", "joao" finds "João"; blank gives all. Genre counts in order, only those with books. For you: first author of any library book in either name order; publisher of three or more library books (brackets and case aside, "[s.n.]" never); not what the library has (ISBN, or title before ":" and first author). `owned` finds a To buy one too. The four shop addresses for an ISBN.
- [ ] **Step 2: Run** `npx vitest run src/releases`. Expected: FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run the web gate.** Expected: PASS. **Commit** `Website: New in Portugal's search, order and For you`.

### Task 3: Adding a new book

**Files:**
- Create: `web/src/releases/addRelease.ts`, `web/src/releases/addRelease.test.ts`

**Interfaces:**
- Consumes: `owned`, `createBook`, `authorsText`, `fillEmpty`, `Lookup`, `BOOK_LIMITS`, `isOverLimit`.
- Produces: `addRelease(store: LibraryStore, b: ReleaseBook, status: 'TO_READ' | 'WISHLIST', lookup: Lookup): { id: string; added: boolean; undo: () => void }`.

- [ ] **Step 1: Failing tests.** It creates one book with the list's title, authors in the library's spelling, ISBN, publisher and year, in the status. A second call, or one the library has, adds nothing (`added: false`, its id). The lookup then fills only what is empty, never over a server limit (an over-long text is left out); a failed or empty lookup changes nothing; a book deleted meanwhile isn't brought back. `undo` removes the book, also before the lookup ends (which then writes nothing); it does nothing once the book was changed by the person since (status, rating, notes, review, tags, shelf, Paper or Ebook).
- [ ] **Step 2: Run** `npx vitest run src/releases/addRelease.test.ts`. Expected: FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run the web gate.** Expected: PASS. **Commit** `Website: adding a new book from the list`.

### Task 4: The page

**Files:**
- Create: `web/src/releases/ReleasesPage.tsx`, `web/src/releases/ReleasesPage.test.tsx`, `web/src/releases/keptReleases.ts`, `web/src/releases/keptReleases.test.ts`
- Modify: `web/src/App.tsx` (lazy route `/releases`, header link), `web/src/shell/BottomBar.tsx`, `web/src/auth/signOut.ts`, `web/src/theme.css`
- Test: `web/src/phoneShell.test.tsx`, `web/src/auth/signOutFilters.test.ts`

**Interfaces:**
- Consumes: Tasks 1 to 3.
- Produces: `ReleasesPage({ store, client?, lookup?, onOpen })`; `type KeptReleases = { month: string; all: boolean; genre: Genre | ''; query: string; forYou: boolean; sort: ReleaseSort }`; `loadKeptReleases(owner)`, `saveKeptReleases(owner, kept)`, `clearKeptReleases()`, as `keptFilters.ts`.

- [ ] **Step 1: Failing tests.**
  - It opens on the newest month with its count, title order, 40 rows and Show more; only that month's file is asked for.
  - Month, genre (with counts), sort and search narrow and order as Task 2; For you appears with its count only when there are any, and narrows.
  - All months loads the others in order with "Loading n of m months…", shows them together, and names one that failed ("June 2026 couldn't be loaded.") with Retry. Turned off while loading, it stops.
  - To read and To buy on a row: added, a message with Undo, the row says "In your library · To read" with Open; Undo puts the buttons back. An owned book says so from the start.
  - Couldn't load: the message and Retry, "You're offline." before it when `navigator.onLine` is false; Retry works.
  - A slow month answered after another was chosen isn't shown; unmounting while loading gives no error.
  - Filters are there after unmounting and mounting; another owner's aren't; a kept month that is gone, a genre with no books, or For you with none falls back to showing everything; unreadable storage too; signing out clears them.
  - Covers are lazy and send no referrer; one without a cover, or that fails, shows the title cover.
  - The header and the phone's More have **New in Portugal** after Book news.
- [ ] **Step 2: Run** `npx vitest run src/releases src/phoneShell.test.tsx src/auth`. Expected: FAIL.
- [ ] **Step 3: Implement.** Rows are a list with the cover and title as one button; the count is a `role="status"`.
- [ ] **Step 4: Run the web gate.** Expected: PASS. **Commit** `Website: New in Portugal`.

### Task 5: A book's details

**Files:**
- Create: `web/src/releases/ReleaseDialog.tsx`, `web/src/releases/ReleaseDialog.test.tsx`
- Modify: `web/src/releases/ReleasesPage.tsx`, `web/src/theme.css`

**Interfaces:**
- Consumes: `Dialog`, `storeLinks`, `addRelease`, `owned`.
- Produces: `ReleaseDialog({ book, owned, lookup, onAdd, onOpen, onClose })`.

- [ ] **Step 1: Failing tests.** Title, authors, publisher, "Lisboa · 2026", "Translated by …" only when there are any, ISBN; the description when the lookup brings one (as text only), and a cover where the list has none; a failed lookup shows the rest. To read / To buy add and the dialog then says "In your library · To read" with Open; owned from the start the same. Where to buy: four links, new tab, `noopener noreferrer`; **View at the National Library** only with a link. Escape and Close return the focus to the row. Closing during the lookup gives no error.
- [ ] **Step 2: Run** `npx vitest run src/releases`. Expected: FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4:** In Chromium at 390×844 and 1200×900 with the real published files (scratch harness, offline store): open, filter, search, For you, All months, add with Undo, details, each shop link's address; filters after another page; light and dark screenshots read by eye; no sideways scroll, no console errors; time to first rows noted.
- [ ] **Step 5: Run the web gate.** Expected: PASS. **Commit** `Website: a new book's details`.
