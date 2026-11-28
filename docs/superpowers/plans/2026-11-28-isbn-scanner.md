# ISBN Scanner, Cover Mode and ISBN Keypad Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** One scanner on Android and on the iPhone/website: a wide frame reading book barcodes and printed ISBNs, a Cover mode for books with neither, and a numeric ISBN keypad with 978-/979- quick fill.

**Architecture:** Pure rules shared in spirit by both apps (ISBN finder, keypad state, scan session outcomes, cover title/author guess), each written once in Kotlin (`shared/commonMain`) and once in TypeScript (`web/src/scan/`) with the same test cases. Android gets its own CameraX screen with ML Kit readers behind a `LiveScanner` platform interface, feeding the existing `BatchScanViewModel`; the website gets a `/scan` page (and a per-shelf one) with `getUserMedia`, ZXing and Tesseract.js loaded on demand.

**Tech Stack:** Kotlin Multiplatform + Compose, CameraX, ML Kit (Play services barcode scanning and text recognition); React + TanStack Router, `@zxing/library@0.21.3`, `tesseract.js@5.1.1`, Vitest.

**Spec:** `docs/superpowers/specs/2026-11-28-isbn-scanner-design.md`

## Global Constraints

- Four parts, each its own PR the user tests: 1) ISBN rules + keypad, 2) Android scanner, 3) iPhone/website scanner incl. shelves, 4) Cover mode on both.
- Barcodes: only EAN-13 starting 978 or 979; any other code (price add-on, non-book EAN) is ignored without a message.
- Printed ISBN: 13 digits starting 978/979 or 10 characters (last may be X), check digit right; letter O read as 0. A printed ISBN waits for **Add**; a barcode is added straight away.
- A book already in the library says "In your library"; nothing is added twice.
- Nothing is read in the cloud; no paid services.
- Frame: about 86% wide, 3.9:1, centred (ISBN mode); 2:3 portrait (Cover mode).
- Keypad copy: "The last digit doesn't match. Check the number." Button labels: "Enter ISBN manually", "978-", "979-", "Look up".
- Cover mode copy: "Found: <publisher>, <year> · Use details"; owned: "In your library".
- Website: scanner libraries load only when the scanner opens (dynamic `import()`); Tesseract worker, core and data from its default CDN (as in the test), cached by the browser.
- Android: camera permission asked when the scanner opens; refused → the old Google scanner loop (barcodes only).
- Gates per part: web `npx tsc -b`, `npm run lint`, `npm test -- --run`, `npm run check:reproducible`, `npm run build`; Android `./gradlew compileCommonMainKotlinMetadata :shared:testAndroidHostTest :androidReader:testDebugUnitTest :androidApp:testDebugUnitTest :androidApp:assembleDebug` then `:androidReader:lintDebug :androidApp:lintDebug`.

## Review Focus

1. The same book held in view for several seconds → listed once, not once per frame (duplicate suppression, Tasks 4 and 6).
2. A back cover whose price add-on or a non-book EAN is read first → nothing happens, no error toast; the ISBN beside it is still read (Tasks 1 and 4).
3. Printed text with a price or a phone number near the ISBN ("€ 12,90", "Tel. 21 123 4567") → never taken as an ISBN (Task 1).
4. Camera refused or absent → Android falls back to Google's scanner; the website says so and keeps "Enter ISBN manually" working (Tasks 4 and 6).
5. Leaving the scanner (Back, another page, the app to the background) → the camera stops; no camera light left on (Tasks 4 and 6).

---

## Part 1 — ISBN rules and the keypad (PR 1)

### Task 1: The ISBN finder, both languages

**Files:**
- Create: `shared/src/commonMain/kotlin/com/mcosta/mybooks/domain/IsbnFinder.kt`
- Create: `web/src/scan/isbnFinder.ts`
- Test: `shared/src/commonTest/kotlin/com/mcosta/mybooks/domain/IsbnFinderTest.kt`, `web/src/scan/isbnFinder.test.ts`

**Interfaces:**
- Produces (Kotlin): `fun isBookBarcode(raw: String): Boolean` (13 digits, 978/979, check digit right); `fun findIsbn(text: String): String?` (the ISBN as printed, 13 or 10 characters, uppercase X); `fun isbnCheckOk(digits: String): Boolean` (13 or 10).
- Produces (TS): `isBookBarcode(raw: string): boolean`, `findIsbn(text: string): string | null`, `isbnCheckOk(digits: string): boolean` from `web/src/scan/isbnFinder.ts`.
- Lookups always go through the existing normalisers (`Isbn.normalize`, `normalizeIsbn`) to 13 digits.

- [ ] **Step 1: Write the failing tests (same cases in both files)**

```ts
expect(findIsbn('ISBN 978-972-0-04714-4')).toBe('9789720047144')
expect(findIsbn('I5BN 978 972 0 04714 4 5 99')).toBe('9789720047144')   // price add-on after it
expect(findIsbn('ISBN 972-0-04714-3')).toBe('9720047143')
expect(findIsbn('ISBN 0-8044-2957-x')).toBe('080442957X')
expect(findIsbn('ISBN 972-O-04714-3')).toBe('9720047143')                // O read as 0
expect(findIsbn('ISBN 978-972-0-04714-5')).toBeNull()                     // wrong check digit
expect(findIsbn('Preço € 12,90 · Tel. 21 123 4567')).toBeNull()
expect(isBookBarcode('9789720047144')).toBe(true)
expect(isBookBarcode('5601234567890')).toBe(false)                         // not a book
expect(isBookBarcode('51299')).toBe(false)                                 // price add-on
```

- [ ] **Step 2:** Run `npx vitest run src/scan/isbnFinder.test.ts` and `./gradlew :shared:testAndroidHostTest --tests '*IsbnFinderTest'` — FAIL (not defined).
- [ ] **Step 3:** Implement both. Algorithm (the one the iPhone test proved): uppercase, O→0; runs matching `[0-9X][0-9X\- ]{8,20}[0-9X]`; inside each run of digits/X, the first 13-window `^97[89]\d{10}$` with a right check, else the first 10-window `^\d{9}[\dX]$` with a right check.
- [ ] **Step 4:** Both runs PASS.
- [ ] **Step 5:** Commit `Scanner: find an ISBN in read text (Kotlin and web)`.

### Task 2: Keypad state, both languages

**Files:**
- Create: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/scan/IsbnKeypadState.kt`, `web/src/scan/keypad.ts`
- Test: `shared/src/commonTest/kotlin/com/mcosta/mybooks/ui/scan/IsbnKeypadStateTest.kt`, `web/src/scan/keypad.test.ts`

**Interfaces:**
- Consumes: `isbnCheckOk` (Task 1).
- Produces (Kotlin): `data class IsbnKeypadState(val digits: String = "")` with `fun press(key: KeypadKey): IsbnKeypadState`, `val grouped: String`, `val verdict: KeypadVerdict` (`Typing`, `Right`, `Wrong`); `sealed interface KeypadKey { data class Digit(val d: Char); data object X; data object Back; data class Prefix(val p: String) }`.
- Produces (TS): `type Keypad = { digits: string }`, `press(k: Keypad, key: KeypadKey): Keypad`, `grouped(k): string`, `verdict(k): 'typing' | 'right' | 'wrong'`.

- [ ] **Step 1: Failing tests (same cases)**

```ts
let k = press({ digits: '' }, { prefix: '978' }); expect(k.digits).toBe('978')
k = press({ digits: '979123' }, { prefix: '978' }); expect(k.digits).toBe('978123')     // replaces the prefix
expect(press({ digits: '978' }, 'X').digits).toBe('978')                                  // X only as 10th
expect(press({ digits: '080442957' }, 'X').digits).toBe('080442957X')
expect(press({ digits: '9789720047144' }, '1').digits).toBe('9789720047144')              // full
expect(grouped({ digits: '9789720047144' })).toBe('978 972 004714 4')
expect(verdict({ digits: '9789720047144' })).toBe('right')
expect(verdict({ digits: '9789720047145' })).toBe('wrong')
expect(verdict({ digits: '97897200' })).toBe('typing')
expect(verdict({ digits: '9720047143' })).toBe('right')                                    // ISBN-10
```

- [ ] **Step 2:** Both FAIL. **Step 3:** Implement (max 13 digits; a 10-character entry is complete only when it doesn't start with 978/979; grouping `3 3 6 1` for 13, `1 3 5 1` for 10). **Step 4:** PASS. **Step 5:** Commit `Scanner: ISBN keypad state`.

### Task 3: The keypad on screen (Android batch scan, website Add page)

**Files:**
- Create: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/scan/IsbnKeypadSheet.kt`, `web/src/scan/IsbnKeypad.tsx`
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/scan/BatchScanScreen.kt` (an "Enter ISBN manually" button pausing the scanner loop, opening the sheet; Look up → `viewModel.scanned(isbn13)`), `web/src/add/AddPage.tsx` (an "Enter ISBN manually" button opening the keypad; Look up → the page's existing ISBN search), `web/src/theme.css`
- Test: `web/src/add/AddPage.test.tsx`, `shared/src/commonTest/.../ui/scan/BatchScanViewModelTest.kt` (only if `scanned` changes)

**Interfaces:**
- Consumes: Task 2 state; `Isbn.normalize` / `normalizeIsbn` for the 13-digit lookup.
- Produces: `@Composable fun IsbnKeypadSheet(onLookUp: (isbn13: String) -> Unit, onDismiss: () -> Unit)`; `IsbnKeypad({ onLookUp, onClose })` (React). Parts 2–4 reuse both.

- [ ] **Step 1:** Failing web test `typingAnIsbnOnTheKeypadLooksItUp`: click "Enter ISBN manually", "978-", digits `9720047144`, see "978 972 004714 4" and ✓, click Look up → the lookup fake is called with `9789720047144`. And `aWrongLastDigitIsExplainedAndNotLookedUp` with `…5`: alert "The last digit doesn't match. Check the number.", Look up disabled.
- [ ] **Step 2:** FAIL. **Step 3:** Implement both (keys at least 44 px; sheet over the scanner on Android). **Step 4:** PASS, then the full gates.
- [ ] **Step 5:** Commit `Scanner: Enter ISBN manually with a 978-/979- keypad`; open **PR 1**; install on the Samsung for the user.

## Part 2 — Android scanner (PR 2)

### Task 4: Live scanner on Android feeding the batch scan

**Files:**
- Create: `shared/src/commonMain/kotlin/com/mcosta/mybooks/platform/LiveScanner.kt`, `shared/src/androidMain/kotlin/com/mcosta/mybooks/platform/AndroidLiveScanner.kt`, `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/scan/RecentReads.kt`, `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/scan/ScanFrame.kt`
- Modify: `gradle/libs.versions.toml` + `shared/build.gradle.kts` (`androidx.camera:camera-camera2/-lifecycle/-view` 1.4.2, `com.google.android.gms:play-services-mlkit-barcode-scanning` 18.3.1; bump only if AGP refuses), `androidApp/src/main/AndroidManifest.xml` (`android.permission.CAMERA`, `uses-feature camera required=false`), `platform/PlatformServices.kt` (`val liveScanner: LiveScanner? = null`), `platform/AndroidCoverCamera.kt` (provide it), `ui/scan/BatchScanViewModel.kt`, `ui/scan/BatchScanScreen.kt`, `ui/MyBooksNavHost.kt` (Home "Scan" → `Routes.SCAN_SEVERAL`)
- Test: `ui/scan/RecentReadsTest.kt`, `ui/scan/BatchScanViewModelTest.kt`, `androidApp/src/test/.../CameraPermissionTest.kt` (manifest declares CAMERA)

**Interfaces:**
- Consumes: Task 1 `isBookBarcode`, `findIsbn`; Task 3 sheet.
- Produces: `sealed interface CameraRead { data class Barcode(val raw: String); data class Text(val text: String) }`; `interface LiveScanner { @Composable fun Camera(modifier: Modifier, frame: ScanFrame, onRead: (CameraRead) -> Unit, onUnavailable: (String) -> Unit) }` (Part 4 adds a shutter); `enum class ScanFrame { Isbn, Cover }` with `val widthFraction`/`aspect` (0.86, 3.9 / 2:3); `class RecentReads(windowMs: Long = 4000, clock: () -> Long)` with `fun fresh(isbn: String): Boolean`; in `BatchScanViewModel`: `ScanResult.Printed` (waiting for Add) and `fun printed(isbn: String)`, `fun confirm(isbn: String)`.

- [ ] **Step 1:** Failing tests: `RecentReadsTest.sameIsbnWithinTheWindowIsNotFresh` (fresh true, then false at +3 s, true again at +5 s); `BatchScanViewModelTest.aPrintedIsbnWaitsForAddThenResolves` (`printed` → item `Printed`, nothing saved; `confirm` → `Added`); `BatchScanViewModelTest.aPrintedIsbnOfABookYouOwnSaysSo` (→ `AlreadyHave` without confirm); `CameraPermissionTest.theAppAsksForTheCamera`.
- [ ] **Step 2:** FAIL. **Step 3:** Implement. CameraX `Preview` + `ImageAnalysis` (keep-only-latest); each frame: barcode scanner on the frame's crop rect; barcodes pass `isBookBarcode` and `RecentReads` → `scanned`; otherwise every ~300 ms text recognition on the crop → `findIsbn` → `RecentReads` → `printed`. The camera is bound to the screen's lifecycle (stops on Back and in the background). Permission refused → `onUnavailable` → the screen runs the old `services.scanner.scan()` loop.
- [ ] **Step 4:** PASS + gates. **Step 5:** Commit `Android: live scanner with a wide frame and printed ISBNs`; **PR 2**; install on the Samsung.

## Part 3 — iPhone/website scanner (PR 3)

### Task 5: Scan session rules (website)

**Files:**
- Create: `web/src/scan/session.ts`
- Test: `web/src/scan/session.test.ts`

**Interfaces:**
- Consumes: `lookup.lookupIsbn`, `addBook(store, found, now, status)`, `findInLibrary`, `placeAtEnd`, `setPlace` (existing).
- Produces: `type ScanItem = { isbn: string; result: 'looking' | 'added' | 'have' | 'notFound' | 'failed' | 'undone' | 'placed' | 'onShelf' | 'printed'; bookId?: string; title?: string; before?: { shelfId, position, status } }`; `class ScanSession(store, lookup, opts: { shelfId?: string; status: Status })` with `scanned(isbn13)`, `printed(isbn13)`, `confirm(isbn13)`, `undo(isbn13)`, `items(): ScanItem[]`, `subscribe(fn)` — outcomes one for one with Android's `BatchScanViewModel`.

- [ ] **Step 1:** Failing tests mirroring Android: `aFoundBookIsAddedAsToRead`, `anOwnedBookIsNotAddedAgain`, `aPrintedIsbnWaitsForConfirm`, `ontoAShelfNewBooksGoAtItsEndInScanOrder`, `ontoAShelfAnOwnedBookMovesAndUndoPutsItBack` (shelf, position and status restored), `aBookAlreadyOnThisShelfStays`, `undoRemovesAnAddedBook`, `aLookupFailureCanBeRetried`.
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** PASS. **Step 5:** Commit `Website: scan session rules`.

### Task 6: The scan page with the live camera

**Files:**
- Create: `web/src/scan/ScanPage.tsx`, `web/src/scan/camera.ts` (`startCamera(video): Promise<MediaStream>`, `stopCamera(stream)`, `cropFrame(video, canvas, frame, scale, gray)`), `web/src/scan/readers.ts` (`loadBarcodeReader()`, `loadTextReader()` — dynamic imports of `@zxing/library` and `tesseract.js`, Tesseract `eng` with whitelist `0123456789X-ISBN `, page mode 6)
- Modify: `web/package.json` (the two dependencies), `web/src/App.tsx` (routes `/scan` and `/physical/shelf/$shelfId/scan`, lazy), `web/src/add/AddPage.tsx` (a "Scan" button), `web/src/physical/ShelfPage.tsx` ("Scan books"), `web/src/theme.css`
- Test: `web/src/scan/ScanPage.test.tsx` (fake camera and readers injected as props)

**Interfaces:**
- Consumes: Task 5 `ScanSession`; Task 3 `IsbnKeypad`; Task 1 finder.
- Produces: `ScanPage({ store, shelfId?, readers?, camera? })` — Part 4 adds Cover mode to it.

- [ ] **Step 1:** Failing tests: `aBarcodeAddsTheBook`, `aPriceCodeIsIgnoredQuietly` (the reader returns `51299` then `5601234567890`: no item, no message), `aPrintedIsbnShowsAddFirst`, `theSameBookInViewIsListedOnce`, `noCameraSaysSoAndTheKeypadStillWorks`, `leavingThePageStopsTheCamera` (unmount and `visibilitychange` → `stopCamera` called), `onAShelfTheTitleNamesTheShelf`.
- [ ] **Step 2:** FAIL. **Step 3:** Implement (barcode tries every ~160 ms, text readings back to back; the camera stays on while the page is open; the bundle check: the main chunk doesn't contain ZXing or Tesseract).
- [ ] **Step 4:** PASS + gates. **Step 5:** Commit `Website: live ISBN scanner, also onto a shelf`; **PR 3**; the user tests on the iPhone.

## Part 4 — Cover mode (PR 4)

### Task 7: The cover guess and adding from a cover, both languages

**Files:**
- Create: `shared/src/commonMain/kotlin/com/mcosta/mybooks/data/covers/CoverGuess.kt`, `web/src/scan/coverGuess.ts`
- Modify: `ui/scan/BatchScanViewModel.kt` (`fun addFromCover(title: String, authors: String, photo: ByteArray)`), `web/src/scan/session.ts` (`addFromCover(title, authors, photo: Blob)`)
- Test: `CoverGuessTest.kt`, `coverGuess.test.ts`, `BatchScanViewModelTest.kt`, `session.test.ts`

**Interfaces:**
- Produces: `data class CoverLine(val text: String, val height: Int)`; `fun guessTitleAuthor(lines: List<CoverLine>): Pair<String, String>` (title = tallest line(s) of letters, joined when adjacent and of similar height; author = a line of 2–4 capitalised words that isn't the title; blank when none); TS `guessTitleAuthor(lines: { text: string; height: number }[]): { title: string; authors: string }`. A new result `CoverAdded`/`'coverAdded'` in the scan list, Undo like `Added`.

- [ ] **Step 1:** Failing tests: guess cases (`["O PRIMO" h90, "BASÍLIO" h88, "Eça de Queirós" h30, "Livros do Brasil" h20]` → `"O Primo Basílio"`, `"Eça de Queirós"` — title in sentence case; nothing readable → blanks); `addFromCoverSavesWithThePhotoAsCover` (no ISBN, cover is a local photo / `uploadCover` called); `addFromCoverOfABookYouOwnSaysSo` (same title + first author → `AlreadyHave`/'have'); onto a shelf → placed at the end.
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** PASS. **Step 5:** Commit `Scanner: cover guess and adding from a cover`.

### Task 8: Cover mode on screen, both apps

**Files:**
- Modify: `platform/LiveScanner.kt` (+ `suspend fun capture(): ByteArray?` on a `CameraHandle` passed out of `Camera`), `AndroidLiveScanner.kt` (CameraX `ImageCapture`; text with line heights from ML Kit `Text.Line.boundingBox`), `ui/scan/BatchScanScreen.kt` (**ISBN | Cover** switch, shutter, the review row with Title/Author fields, To read/To buy, Add, the catalogue line), `web/src/scan/ScanPage.tsx` + `readers.ts` (Tesseract `eng+por`, no whitelist, line heights from `data.lines[].bbox`)
- Test: `web/src/scan/ScanPage.test.tsx` (`coverModeProposesTitleAndAuthorAndAdds`, `aCatalogueMatchOffersUseDetails` — only on same title and first author; publisher/year/ISBN filled, cover kept), `BatchScanViewModelTest.kt` (`useDetailsFillsPublisherYearAndIsbnKeepingThePhoto`)

**Interfaces:**
- Consumes: Task 7; catalogue search — Android `container.publicSearch::search` (as `ShelfPhotoViewModel`), website `lookup.searchTitle`.

- [ ] **Step 1:** Failing tests above. **Step 2:** FAIL. **Step 3:** Implement (the photo is cropped to the 2:3 frame before saving). **Step 4:** PASS + gates.
- [ ] **Step 5:** Commit `Scanner: Cover mode for books without an ISBN`; **PR 4**; install on the Samsung; the user tests both phones.
