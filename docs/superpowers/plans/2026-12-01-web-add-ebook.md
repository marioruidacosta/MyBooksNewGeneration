# Add an Ebook on the Website Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a book on the website gets Add an ebook (installed app), working as Android's; the Paper | Ebook choice is as wide as Suggest to a friend.

**Architecture:** `epubFile.ts` reads an EPUB's own description straight from slices of the file and says what it is. `AddEbook.tsx` shows the match and keeps the file through one function, `keepEbook`, that undoes everything when the file can't be kept.

**Tech Stack:** React 18 + TypeScript, `fflate`, Vitest + Testing Library + fake-indexeddb.

**Spec:** `docs/superpowers/specs/2026-12-01-web-add-ebook-design.md`

## Global Constraints

- Copy exactly as in the spec (design points 2 to 7).
- Installed app only (`isInstalled()`); nothing of the file is sent anywhere; no new dependency.
- A part of the zip is read only when it unpacks to 2 MB at most.
- `EBOOK` is written before the file is kept (a file of a paper book is let go), and undone when keeping fails.
- Web gate as before: tsc, lint (17 known warnings), tests, `check:reproducible`, build. `/verify` before each code commit. Push, PR and merge (which publishes) each need the user's OK.

## Review Focus

- An EPUB with no title, several creators, "Last, First" creators, no ISBN, entities in the XML, or a package document in a subfolder: Task 1 tests each.
- A broken, truncated, hostile (claims to unpack to gigabytes, broken XML) or protected file: a clear message, nothing kept, no crash. Task 1.
- The device is out of room: no leftover book, shelf and choice back. Task 2 `aFileThatCantBeKeptLeavesEverythingAsItWas`.
- Picking a second file while the first is shown or being kept: the last one picked is the one shown; nothing is kept twice. Task 3.
- A title and author that match a book only because both authors are empty: a new book, not a wrong match. Task 1.

---

### Task 1: What an EPUB says about itself

**Files:**
- Create: `web/src/ebooks/epubFile.ts`, `web/src/ebooks/epubFile.test.ts`
- Modify: `web/src/ebooks/EbookOptions.tsx` (`looksLikeEpub` goes; `inspectEpub` in its place), `web/src/ebooks/testZip.ts` (a `testEpub` helper)
- Test: `web/src/ebooks/EbookOptions.test.tsx`

**Interfaces:**
- Produces: `type Inspected = { kind: 'epub'; found: Found } | { kind: 'adobe' | 'protected' | 'notEpub' }`; `inspectEpub(file: File): Promise<Inspected>` (never throws); `personName(raw: string): string`; `titleFromFileName(name: string): string`; `EPUB_PROBLEMS: Record<'adobe' | 'protected' | 'notEpub', string>`; `matchEbook(found: Found, books: Book[]): Book | undefined`; in `testZip.ts` `testEpub(opf?: string, extra?: [string, string][]): Uint8Array<ArrayBuffer>`.

- [ ] **Step 1: Failing tests.**
  - `inspectEpub`: title, two creators, ISBN from `urn:isbn:…` and from a bare ISBN-10 (normalised to 13), an identifier that is no ISBN skipped; "Queirós, Eça de" gives "Eça de Queirós"; "King, Martin Luther, Jr." gives "Martin Luther King Jr."; `&amp;` decoded; package document at `OEBPS/content.opf`, and one named with a percent-encoded space; a deflated entry as well as a stored one (zip made with `fflate`'s `zipSync`).
  - No title: the file name; `""` gives "Untitled". Unreadable XML: still an EPUB, named by its file.
  - `rights.xml` gives `adobe`; `encryption.xml` with `http://ns.adobe.com/adept` gives `adobe`; with only `http://www.idpf.org/2008/embedding` or `http://ns.adobe.com/pdf/enc#RC` gives `epub`; with another algorithm `protected`.
  - A PDF, an empty file, a cut zip, a zip with no container give `notEpub`. A package document that claims 3 GB unpacked is not read: named by its file, and nothing hangs.
  - `matchEbook`: by ISBN; by title before ":" and first author in either name order; not by title alone when neither has an author.
  - `EbookOptions`: a protected file says its message and nothing is kept.
- [ ] **Step 2: Run** `npx vitest run src/ebooks`. Expected: FAIL.
- [ ] **Step 3: Implement.** Entries come from the central directory (the code of `looksLikeEpub`), each read by slicing the file at its local header; `fflate` `inflateSync` with an output of the claimed size. Title, creators and identifiers with `DOMParser` (`application/xml`), by local name.
- [ ] **Step 4: Run the web gate.** Expected: PASS. **Commit** `Website: what an EPUB says about itself`.

### Task 2: Keeping an ebook, all or nothing

**Files:**
- Create: `web/src/ebooks/keepEbook.ts`, `web/src/ebooks/keepEbook.test.ts`

**Interfaces:**
- Consumes: `addBook`, `chooseEbook`, `isEbook`, `statusChange`, `EbookShelf`, `keepStorage`.
- Produces: `isPaperForSure(book: Book, ebookIds: ReadonlySet<string>): boolean`; `keepEbook(store: LibraryStore, shelf: EbookShelf, file: File, found: Found, existing: Book | undefined, read: boolean): Promise<string>` (the book's id; throws what the shelf threw).

- [ ] **Step 1: Failing tests.**
  - A new book: To read, `EBOOK`, its file kept; with `read` it is Reading with a start date.
  - An existing one keeps its status; with `read` To read and To buy become Reading, Read stays Read.
  - A paper one on a shelf: `EBOOK`, off the shelf, file kept. An ebook with a leftover shelf keeps it.
  - `aFileThatCantBeKeptLeavesEverythingAsItWas`: `put` rejects: a new book is gone; a paper one has its choice and shelf back; status unchanged; the error is passed on.
  - The first file asks to keep the storage; later ones don't.
  - `isPaperForSure`: PAPER; on a shelf and never chosen; not for EBOOK on a leftover shelf, a record, or never chosen on no shelf.
- [ ] **Step 2: Run** `npx vitest run src/ebooks/keepEbook.test.ts`. Expected: FAIL.
- [ ] **Step 3: Implement**; the status changes only after the file is kept. `addBook` and Task 1's `found` go through the server's limits already.
- [ ] **Step 4: Run the web gate.** Expected: PASS. **Commit** `Website: an ebook is kept all or nothing`.

### Task 3: Add an ebook on Add a book, and the choice's width

**Files:**
- Create: `web/src/add/AddEbook.tsx`, `web/src/add/AddEbook.test.tsx`
- Modify: `web/src/add/AddPage.tsx`, `web/src/App.tsx` (`onRead` to `/book/$id/read`), `web/src/theme.css`
- Test: `web/src/add/AddPage.test.tsx`, `web/src/theme.test.ts`

**Interfaces:**
- Consumes: `inspectEpub`, `matchEbook`, `EPUB_PROBLEMS`, `keepEbook`, `isPaperForSure`.
- Produces: `AddEbook({ store, installed, shelf, onOpen, onRead })`; `AddPage` gains `installed?`, `shelf?`, `onRead?: (id: string) => void`.

- [ ] **Step 1: Failing tests.**
  - The parts in order: Scan with the camera, Enter ISBN manually, Add an ebook, then Paste ISBNs.
  - Installed: picking shows title, authors, "New book"; **Read now** and **Add to To read**. Read now keeps the file and calls `onRead(id)`; Add to To read shows "Added Os Maias." and **Open it**, and clears the choice.
  - Existing: "Already in To read" and **Add the file to this book**.
  - A paper book and a book with a file here ask with the exact words; declined, nothing changes and the buttons stay.
  - Each problem's message; a shelf that can't open says "Couldn't keep the ebook (This device can’t keep ebooks.)."
  - A second pick replaces what is shown; buttons are disabled while keeping, and a double press keeps once.
  - Browser tab: the button is disabled and "Add ebooks in the MyBooks app on your phone" shows.
  - theme: `.medium-choice` has no `max-width`.
- [ ] **Step 2: Run** `npx vitest run src/add src/theme.test.ts`. Expected: FAIL.
- [ ] **Step 3: Implement.** The file input is as EbookOptions' (`accept=".epub,application/epub+zip"`, cleared after each pick).
- [ ] **Step 4:** In Chromium at 390×844, installed harness: add `plain.epub` as new and Read now; add it again (asks to replace); a paper book; a browser-tab view; the Paper | Ebook choice and Suggest to a friend measure the same width (±1 px); light and dark screenshots read by eye; no sideways scroll, no console errors.
- [ ] **Step 5: Run the web gate.** Expected: PASS. **Commit** `Website: Add an ebook`.
