# Paper or Ebook, Lending and Website Changes Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Each book is Paper or Ebook (synced), with the shelf or the ebook's options in "Where it is" in both apps; on the website Started is read-only, lending works as in Android, the library's filters last, and Add a book has no search box.

**Architecture:** A nullable `medium` column (`PAPER`/`EBOOK`) travels as any book field. One pure rule, `isEbook(book, ebookIds)`, is written once per app; everything about shelves reads only the paper books. Choosing Paper writes the field and drops the synced ebook record; each device then removes its own file when it sees a chosen `PAPER`.

**Tech Stack:** Supabase (pgTAP in CI); React 18 + TypeScript, Vitest + Testing Library + fake-indexeddb; Kotlin Multiplatform, Room, Compose.

**Spec:** `docs/superpowers/specs/2026-12-01-paper-or-ebook-design.md`

## Global Constraints

- Values exactly `PAPER`, `EBOOK`, or null; any other value reads as null.
- `isEbook`: the chosen value, else whether the book has a live ebook record. Never from the shelf.
- A file is removed only where `medium` is `PAPER` (chosen). Never for null. Never because two copies were combined or a backup restored.
- Copy, exactly: **Where it is**; **Paper** / **Ebook**; **Add ebook**, **Read**, **Replace**, **Remove**; "Taken off the shelf" + **Undo**; "Change to Paper? Any ebook file of this book is removed from all your devices, with your place and bookmarks. Quotes stay."; "This is a paper book. Adding the file makes it an ebook and takes it off its shelf."; "This is an ebook. Change it to Paper on its page first."; "Read it in the MyBooks app on your phone"; **Lend this book**, **Lent to**, **Lend**, "Lent to Ana since 3 Nov 2026" (each app's date format), **Returned**; "Started on …" / "Start date not set".
- Returned clears `lent_to` and `lent_on`. No return date.
- Raw DAOs in sync code, `Syncing*` DAOs elsewhere (see the warning in `LibrarySpace`).
- Web gate: `cd web && npx tsc -b && npm run lint && npm test -- --run && npm run check:reproducible && npm run build` (17 known lint warnings, 18 with the git-excluded scratch file).
- Android gate: `./gradlew compileCommonMainKotlinMetadata :shared:testAndroidHostTest :androidReader:testDebugUnitTest :androidApp:testDebugUnitTest :androidApp:assembleDebug --continue`, then lint on its own.
- `/verify` before each code commit. Push, PR, the live migration, merge and phone install each need the user's OK; the live migration goes in before the merge.

## Review Focus

- A file deleted without the user having asked (duplicates merged, first sign-in, library transfer, backup restored): Tasks 1 and 8 pin the combining; Tasks 3 and 10 pin that only a chosen `PAPER` removes.
- Paper chosen on a computer while the iPhone or Samsung is off: the file goes when that device learns of it, not before. Task 3 `nothingIsRemovedBeforeTheLibraryHasLoaded`, Task 10 `aPaperChoiceFromElsewhereRemovesTheFile`.
- Paper, then an ebook added on another device: the later Ebook wins and its file stays. Task 10 `aLaterEbookKeepsItsFile`.
- A book with a shelf and an ebook record, never chosen: shows as Ebook, isn't drawn on the shelf, and choosing Paper shows its shelf again. Tasks 2, 4, 9, 11.
- Session storage unreadable, or holding a tag that is gone: the library opens unfiltered, never empty by surprise. Task 6.

---

### Task 1: The field on the server and the website

**Files:**
- Create: `supabase/migrations/2026120101_book_medium.sql`, `supabase/tests/book_medium_test.sql`
- Modify: `web/src/sync/{model,codec,twin}.ts`, `web/src/add/addBook.ts`, `web/src/io/{backup,goodreads,importPlan}.ts`, `web/src/tidy/mergeBooks.ts`, `web/test/fixtures/sync-rows.json`, and every `Book` literal tsc names (tests, `preview.tsx`)
- Test: `web/src/sync/{codec,twin}.test.ts`, `web/src/io/{backup,importPlan}.test.ts`, `web/src/tidy/tidy.test.ts`

**Interfaces:**
- Produces: `type Medium = 'PAPER' | 'EBOOK'`, `Book.medium: Medium | null`; server field `medium`; `combineMedium(a: unknown, b: unknown): Medium | null` in `sync/twin.ts`.

- [ ] **Step 1: Migration and pgTAP test.** Migration: `alter table library_books add column medium text check (medium in ('PAPER', 'EBOOK'));` with a comment in the style of `2026112901`. Test, in the style of `book_shelf_place_test.sql`: `EBOOK` comes back on pull; an older change doesn't win; a newer one does; `CD` is set aside and changes nothing; `hasnt_column` on `shared_books`. It runs in CI only (no local Docker).
- [ ] **Step 2: Failing web tests.**
  - codec: `medium` round-trips for `PAPER`, `EBOOK` and null; `rowToBook` of `CD` gives null.
  - twin: `combineMedium` gives `EBOOK` for EBOOK with PAPER, EBOOK or null in either order; `PAPER` for two PAPER; null otherwise. `combineRows` uses it whatever the times, and times it so the result wins in both stored rows (`max(kt, ot) + 1` when it differs from either side).
  - backup: a book's `medium` survives export and import; an old file without it gives null. Import onto a book with a choice keeps that choice.
  - tidy: merging an EBOOK drop into a PAPER keep gives `EBOOK`, labelled "paper or ebook" in `changes`.
- [ ] **Step 3: Run** `npx vitest run src/sync src/io src/tidy`. Expected: FAIL on the new tests.
- [ ] **Step 4: Implement**, following `edition`/`translator` everywhere they appear. `addBook` and Goodreads give null.
- [ ] **Step 5: Run the web gate.** Expected: PASS. **Commit** `Book medium: server column and website field`.

### Task 2: The rule, and shelves for paper only (website)

**Files:**
- Create: `web/src/book/medium.ts`, `web/src/book/medium.test.ts`
- Modify: `web/src/sync/store.ts`, `web/src/physical/{model,places}.ts` and its pages (`PhysicalLibraryPage`, `BookcasePage`, `BookcaseEditPage`, `ShelfPage`, `WithoutPlacePage`, `PickBooksDialog`, `WhereItIs`), `web/src/scan/{session.ts,ScanPage.tsx}`
- Test: `web/src/physical/{model.test.ts,physical.test.tsx,places.test.ts}`, `web/src/scan/session.test.ts`, `web/src/sync/store.test.ts`

**Interfaces:**
- Consumes: `Book.medium`.
- Produces: `isEbook(book: Book, ebookIds: ReadonlySet<string>): boolean`; `store.paperBooks(): Book[]` (memoised, reset with `booksMemo`); `withoutPlace(books, cases)` and `findInHome(books, cases, query)`, given paper books; scan result `'ebook'`.

- [ ] **Step 1: Failing tests.**
  - `isEbook`: EBOOK is true; PAPER with a record is false; null with a record is true (also with a shelf); null without is false.
  - `paperBooks` is the same array until data changes, and leaves out ebooks.
  - physical: an EBOOK with a `shelfId` is not drawn, counted, found, listed without a place, or offered to pick; a null-medium book with a record and a shelf likewise; a PAPER one with a record is.
  - places: `moveOnShelf` counts its index among paper books only.
  - scan onto a shelf of an EBOOK (by ISBN and by cover): result `'ebook'`, no field of the book changes, and the row reads "This is an ebook. Change it to Paper on its page first." with no Undo.
- [ ] **Step 2: Run** `npx vitest run src/physical src/scan src/book/medium.test.ts src/sync/store.test.ts`. Expected: FAIL.
- [ ] **Step 3: Implement.** Physical pages read `store.paperBooks()` in place of `store.books()`; `places.others` too. `clearPlaces` keeps every book (it only clears). `session.moveOnto` checks `isEbook(book, store.ebookIds())` before anything is written.
- [ ] **Step 4: Run the web gate.** Expected: PASS. **Commit** `Website: shelves hold paper books only`.

### Task 3: A Paper book has no file (website)

**Files:**
- Create: `web/src/book/chooseMedium.ts`, `web/src/book/chooseMedium.test.ts`
- Modify: `web/src/ebooks/{ebookFiles,shelf}.ts`, `web/src/sync/store.ts`
- Test: `web/src/ebooks/{EbookSection.test.tsx,shelf.test.ts}`, `web/src/sync/store.test.ts`

**Interfaces:**
- Produces: `store.forgetEbook(bookId: string): void` (marks the book's `ebooks` row and its `bookmarks` rows deleted; nothing when there are none); `EbookShelf.ids(): Promise<string[]>` (keys only); `choosePaper(store, book): void` (writes `PAPER`, then `forgetEbook`); `chooseEbook(store, book): () => void` (writes `EBOOK`, takes it off its shelf; returns the undo, which puts back the shelf pair and the former `medium`).

- [ ] **Step 1: Failing tests.**
  - `forgetEbook` writes `deleted: true` on exactly those rows and queues them; quotes stay.
  - `choosePaper` / `chooseEbook` write as above; the shelf pair goes back together on undo; `choosePaper` leaves a kept shelf value as it is.
  - Pruning: `choosingPaperRemovesTheFile` (file, place, bookmarks, highlights gone); `aBookNeverChosenKeepsItsFile`; `anEbookKeepsItsFile`; `nothingIsRemovedBeforeTheLibraryHasLoaded` (PAPER and `hasPulled` false).
  - Adoption: `aFileAlreadyHereMakesItsBookAnEbook` (null becomes EBOOK once loaded; PAPER is never overwritten; before loading nothing is written).
- [ ] **Step 2: Run** `npx vitest run src/ebooks src/book/chooseMedium.test.ts src/sync/store.test.ts`. Expected: FAIL.
- [ ] **Step 3: Implement.** `useEbookPruning` keeps its same-list guard; its key becomes each live book's id and medium, its live set the books whose medium isn't PAPER; adoption runs in the same pass from `ids()`.
- [ ] **Step 4: Run the web gate.** Expected: PASS. **Commit** `Website: a Paper book keeps no ebook file`.

### Task 4: Where it is (website)

**Files:**
- Modify: `web/src/physical/WhereItIs.tsx`, `web/src/book/{BookPage,AtAGlance}.tsx`, `web/src/ebooks/EbookSection.tsx` (renamed `EbookOptions.tsx`, no section or heading of its own), `web/src/theme.css`
- Test: `web/src/physical/physical.test.tsx`, `web/src/book/{BookPage,BookPageOrder}.test.tsx`, `web/src/ebooks/EbookSection.test.tsx` (renamed with it)

**Interfaces:**
- Consumes: `isEbook`, `choosePaper`, `chooseEbook`.
- Produces: `EbookOptions({ store, bookId, installed, shelf, onRead })`; `WhereItIs` gains `installed`, `shelf`, `onRead`.

- [ ] **Step 1: Failing tests.**
  - A radio group named "Paper or ebook" with **Paper** and **Ebook**, the right one checked for each of the four `isEbook` cases.
  - Paper shows Put on a shelf and no ebook option; Ebook, installed, shows Add ebook, or the file line with Read, Replace, Remove, and no shelf option.
  - Choosing Ebook on a shelved book: "Taken off the shelf", and Undo restores shelf and choice. On an unplaced one: no message.
  - Choosing Paper asks with the exact text, always (also in a browser tab with no record); cancelled, nothing is written; accepted, `PAPER`.
  - A kept shelf shows again after choosing Paper.
  - Adding a file leaves the book chosen `EBOOK`.
  - Browser tab, Ebook: Read disabled, the phone line when there is a record, the hint; no Add, Replace, Remove.
  - To buy: nothing; with a file on this device, only the ebook's options and no radio group.
  - The book page has no "Ebook" heading, and At a glance has no "Ebook:" line.
- [ ] **Step 2: Run** `npx vitest run src/physical src/book src/ebooks`. Expected: FAIL.
- [ ] **Step 3: Implement.** Adding a file writes `EBOOK` before `shelf.put`, so pruning never sees a file of a Paper book. Existing ebook-section tests move to the new place, keeping what they prove.
- [ ] **Step 4: Run the web gate.** Expected: PASS. **Commit** `Website: Where it is holds the shelf or the ebook`.

### Task 5: Started and lending (website)

**Files:**
- Create: `web/src/book/LoanSection.tsx`, `web/src/book/LoanSection.test.tsx`
- Modify: `web/src/book/{BookPage,AtAGlance}.tsx`; Test: `web/src/book/BookPage.test.tsx`

**Interfaces:**
- Produces: `LoanSection({ store, book, now? })`.

- [ ] **Step 1: Failing tests.**
  - Reading shows "Started on …" for a start, "Start date not set" without; no field labelled "Started". Choosing Reading sets it to today.
  - At home: **Lend this book** opens a dialog titled "Lend this book" with Lent to and a date (today). Lend is disabled for a blank name; it writes the trimmed name (100 at most) and the day.
  - Lent: "Lent to Ana since …" (no "since" without a date) and **Returned**, which writes both fields null.
  - To buy: nothing, unless lent.
  - At a glance and the section use the same words ("since").
- [ ] **Step 2: Run** `npx vitest run src/book`. Expected: FAIL.
- [ ] **Step 3: Implement** with the existing `Dialog` and `DateField`. The Lending fieldset and the Started field go.
- [ ] **Step 4: Run the web gate.** Expected: PASS. **Commit** `Website: lending as in the app; Started is shown, not typed`.

### Task 6: The library's filters last (website)

**Files:**
- Create: `web/src/library/keptFilters.ts`, `web/src/library/keptFilters.test.ts`
- Modify: `web/src/library/LibraryPage.tsx`, `web/src/auth/signOut.ts`, the Vitest setup (clears `sessionStorage` between tests); Test: `web/src/library/LibraryPage.test.tsx`, the sign-out test

**Interfaces:**
- Produces: `type Kept = { filters: Filters; sorting: SortingState }`; `loadKept(owner: string): Kept`; `saveKept(owner: string, kept: Kept): void`; `clearKept(): void`. Session key `mybooks.library.filters.<owner>`.

- [ ] **Step 1: Failing tests.**
  - Round trip; another owner's are not read; unreadable JSON, wrong shapes (unknown status, unknown column, non-text query) and throwing storage give `NO_FILTERS` and no sorting.
  - LibraryPage: search, status, tag, lent and sort are there after unmounting and mounting again; ticked rows aren't; a kept tag no book has is dropped and the books show; clearing the filters is kept too.
  - Signing out clears every account's.
- [ ] **Step 2: Run** `npx vitest run src/library src/auth`. Expected: FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run the web gate.** Expected: PASS. **Commit** `Website: the library keeps its filters`.

### Task 7: Add a book without the search box (website)

**Files:**
- Modify: `web/src/add/AddPage.tsx`, `web/src/theme.css` (rules only the search used); Test: `web/src/add/AddPage.test.tsx`

- [ ] **Step 1: Failing tests.** No searchbox, no "ISBN or title", no Search button. The parts are Scan with the camera, Enter ISBN manually, Paste ISBNs, in that order. The keypad's ISBN, and `initialIsbn`, are looked up, shown and added as before; an invalid `initialIsbn` says "That ISBN isn't valid. Check the digits." Tests that typed into the box move to the keypad or `initialIsbn`; tests of title search go.
- [ ] **Step 2: Run** `npx vitest run src/add`. Expected: FAIL.
- [ ] **Step 3: Implement**; `searchTitle` stays in `lookup.ts` (scan and tidy use it).
- [ ] **Step 4: Run the web gate.** Expected: PASS. **Commit** `Website: Add a book without the search box`.

### Task 8: The field on Android

Paths are under `shared/src/commonMain/kotlin/com/mcosta/mybooks/` in Tasks 8 to 11.

**Files:**
- Modify: `domain/Book.kt`, `data/db/{BookEntity,AppDatabase}.kt` (v11, `MIGRATION_10_11`), `sync/{SyncCodec,FirstMerge}.kt`, `data/backup/BackupSerializer.kt`, `data/BookRepository.kt`, `library/LibraryTransfer.kt`; the generated `shared/schemas/…/11.json` is committed
- Test: `SyncCodecTest`, `BookRepositoryBackupTest`, `BookRepositoryCollectionsTest`, and the existing first-merge, library-transfer and migration tests

**Interfaces:**
- Produces: `enum class BookMedium { PAPER, EBOOK }`, `Book.medium: BookMedium? = null`; `fun combineMedium(a: BookMedium?, b: BookMedium?): BookMedium?` in `domain/Book.kt`; `BookRepository.setMedium(id: Long, medium: BookMedium?)`.

- [ ] **Step 1: Failing tests.** Codec round trip, and an unknown name gives null; migration 10 to 11 keeps a book and gives null; backup round trip and an old backup; restoring onto a book with a choice keeps it, whatever the backup says; `withEdits` carries `medium`; `combineMedium` as in Task 1. First merge and transfer: `twinsOneWithAnEbookStayAnEbook` (the local twin has a live ebook record or EBOOK and the merged row says PAPER: the result is EBOOK, stamped now and queued); two PAPER twins stay PAPER.
- [ ] **Step 2: Run** `./gradlew :shared:testAndroidHostTest`. Expected: FAIL (compile first, then the asserts).
- [ ] **Step 3: Implement**, following `edition`/`translator`.
- [ ] **Step 4: Run the Android gate.** Expected: PASS. **Commit** `Android: a book's medium`.

### Task 9: The rule, and shelves for paper only (Android)

**Files:**
- Create: `physical/Medium.kt`
- Modify: `physical/PhysicalLibrary.kt`, `ui/physical/{PhysicalLibraryViewModel,PhysicalLibraryScreen,PickBooksSheet,ShelfScreen}.kt`, `ui/scan/BatchScanViewModel.kt` and the screen that shows its rows
- Test: `PhysicalLibraryTest`, `PhysicalLibraryViewModelTest`, the batch-scan view model test, `PhysicalLibraryUiTest`

**Interfaces:**
- Consumes: `Book.medium`.
- Produces: `fun Book.isEbook(ebookIds: Set<Long>): Boolean`; `fun List<Book>.paper(ebookIds: Set<Long>): List<Book>`; `PhysicalState.books` holds paper books only and `ebookIds` leaves the state; `withoutPlace(bookcases)` and `findInHome(bookcases, query)`; `ScanResult.IsEbook(book: Book)`.

- [ ] **Step 1: Failing tests**: the cases of Task 2, with `ScanResult.IsEbook` and the exact text; nothing is written and there is no Undo.
- [ ] **Step 2: Run** `./gradlew :shared:testAndroidHostTest`. Expected: FAIL.
- [ ] **Step 3: Implement**; the scan reads `repo.observeEbookBookIds().first()`.
- [ ] **Step 4: Run the Android gate.** Expected: PASS. **Commit** `Android: shelves hold paper books only`.

### Task 10: Files follow the choice (Android)

**Files:**
- Create: `data/ebooks/PaperSweep.kt`, `PaperSweepTest.kt`
- Modify: `data/ebooks/EbookRepository.kt`, `library/LibrarySpace.kt`, `ui/ebooks/{AddEbookViewModel,AddEbookScreen,ClassicsViewModel,ClassicsScreen}.kt`
- Test: `EbookRepositoryTest`, `AddEbookViewModelTest`, `ClassicsViewModelTest`

**Interfaces:**
- Consumes: `setMedium`, `isEbook`.
- Produces: `EbookRepository.forget(bookId: Long)` (the file in every format, the record and the bookmarks, through the syncing DAOs; quotes stay); `EbookRepository.choosePaper(bookId: Long)` (PAPER, then `forget`); `EbookRepository.chooseEbook(bookId: Long): suspend () -> Unit` (EBOOK and off the shelf; returns the undo); `class PaperSweep(books: Flow<List<Book>>, files: EbookFiles, forget: suspend (Long) -> Unit) { suspend fun run() }`; `AddEbookState.Ready.paper: Boolean`; in the Classics view model's state `confirmPaper: Classic?`, with `confirmPaper()` and `dismissPaper()`.

- [ ] **Step 1: Failing tests.**
  - `add` sets EBOOK and takes the book off its shelf before the record is written; a failed store changes neither.
  - `choosePaper`, `chooseEbook` and its undo; `forget` leaves quotes.
  - Sweep: `aPaperChoiceFromElsewhereRemovesTheFile` (also when sync already removed the record, so it looks at the files); `aBookNeverChosenKeepsItsFile`; `aLaterEbookKeepsItsFile`; each PAPER book's files are looked at once until it leaves PAPER and comes back.
  - `paper` is true for an existing match that is chosen PAPER, or not an ebook and on a shelf; false otherwise. Read now and Add ask with the exact text first. Classics asks before downloading; dismissed, nothing is downloaded and no book changes.
- [ ] **Step 2: Run** `./gradlew :shared:testAndroidHostTest`. Expected: FAIL.
- [ ] **Step 3: Implement.** `LibrarySpace.open()` launches `run()` in `spaceScope`.
- [ ] **Step 4: Run the Android gate.** Expected: PASS. **Commit** `Android: a Paper book keeps no ebook file`.

### Task 11: Where it is (Android)

**Files:**
- Modify: `ui/physical/WhereItIsCard.kt`, `ui/ebooks/EbookCard.kt` (becomes `EbookOptions`, no card; `ReadButton` goes), `ui/detail/{BookDetailScreen,BookDetailViewModel}.kt`, `ui/MyBooksNavHost.kt` if a parameter changes
- Test: `PhysicalLibraryUiTest`, the book-detail view model test, `ScreenshotTest` scenes that show the old card

**Interfaces:**
- Consumes: `EbookRepository.choosePaper` / `chooseEbook`, `isEbook`.
- Produces: `WhereItIsCard(book, ebook: Boolean, shelf: (@Composable () -> Unit)?, ebookOptions: (@Composable () -> Unit)?, onPaper: () -> Unit, onEbook: () -> Unit)`; `BookDetailViewModel.isEbook: StateFlow<Boolean>`, `choosePaper()`, `chooseEbook(onTakenOff: (undo: () -> Unit) -> Unit)`.

- [ ] **Step 1: Failing tests.** The Task 4 cases that apply here: a two-part choice (Material 3 single-choice segmented buttons), each side's options, the Paper question always asked, Undo only when a shelf was left, To buy with and without a file on the phone; Read / **Replace** / Remove with a file; "Ebook on another device" + Add it here; "Ebook file not on this phone" + Add it again; no physical library gives the choice and the ebook's options; no reader gives no ebook options. The page has no Ebook card and no separate Read button.
- [ ] **Step 2: Run** `./gradlew :androidApp:testDebugUnitTest :shared:testAndroidHostTest`. Expected: FAIL.
- [ ] **Step 3: Implement**; Replace calls `onAddEbookFile` (the Add screen already asks when a file is replaced).
- [ ] **Step 4: Run the Android gate and lint.** Expected: PASS. **Commit** `Android: Where it is holds the shelf or the ebook`.

### Task 12: Real checks

- [ ] **Step 1:** In Chromium at 390×844, in the scratch preview with an installed-app book page: Paper to Ebook (Undo), Add ebook, Read, Replace, Paper (cancel, then accept) and the file is gone; lending out and back; filters kept after visiting another page; Add a book. Expected: each as the spec says, no page scrolling sideways, no console errors.
- [ ] **Step 2:** Light and dark screenshots of both sides of the choice in both apps, read by eye.
- [ ] **Step 3:** Run both gates once more. Expected: PASS. Update `docs/` pages that describe the Ebook section, if any, and **commit**.

After the final review: ask for OK to push and open the PR; with CI (pgTAP included) green, ask for OK to apply `2026120101_book_medium.sql` to the live database, then to merge (publishes the website), then to install on the Samsung.
