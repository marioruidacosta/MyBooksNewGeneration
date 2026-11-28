# ISBN scanner with a wide frame and printed-ISBN reading — design

Date: 2026-11-28. Status: for the user's approval.

## Intent

Adding books by camera should work the way book barcodes are: a wide, short frame for the EAN-13 on the back cover
(often next to a 5-digit price code), and, for older books with no barcode, reading the ISBN printed as text (as CLZ
Books does). It must work on Android and on the iPhone app (the website installed from Safari), for both uses the
user has: going along a shelf adding many books, and adding one at a time (for example in a bookshop).

## Goals

- One scanner screen on both phones: live camera, a wide frame, a list of what was read underneath, Done.
- Barcodes read straight away; only EAN-13 starting 978 or 979 counts (the price add-on and other codes are ignored).
- With no barcode, the same frame reads printed numbers: "ISBN", hyphens and spaces allowed, ISBN-13 and ISBN-10
  (final X allowed). A number is kept only if its check digit is right.
- A printed ISBN waits for a tap (**Add**), so a misread never adds a wrong book. A barcode is added without asking.
- A book already in the library shows "In your library" and is not added again.
- iPhone: works as a Home Screen app and in Safari.

## Non-goals

- No cloud recognition (no paid APIs): everything is read on the phone.
- No reading of titles or covers here (the shelf photo already does spines).
- No change to how a found book is looked up or saved: the scanner only produces ISBNs.

## Anti-goals

- A wrong book added from a misread number.
- A screen that asks for the camera per book.

## What the test showed (iPhone, 2026-11-28, `docs/scan-test.html`)

- Barcode (ZXing, EAN-13 on the frame's part, ~6 tries a second): read 2.2 s after Start, aiming included.
- Printed ISBN (Tesseract, whitelist `0123456789X-ISBN `, the frame's part ×2 in grey): found the ISBN, about
  0.14 s per reading.
- Home Screen app: iOS asks for the camera at every launch. That is iOS's rule for Home Screen web apps and can't be
  changed; the scanner keeps the camera on while its screen is open, so it is one prompt per scanning session.

## Approaches considered

- **A. Own live camera screen on both phones (chosen by the user).** Android: CameraX preview + ML Kit barcode
  scanning + the ML Kit text recognition the app already uses (Play services), both on the frame's part of each
  picture. iPhone/website: `getUserMedia` video + ZXing for barcodes + Tesseract.js for printed numbers. Same screen
  and behaviour on both. Costs: Android asks for the camera permission (the current scanner needs none) and adds
  CameraX; the website downloads the text reader (a few MB) on first use.
- B. Keep Google's ready-made scanner on Android and add a photo-based "Read printed ISBN"; on the iPhone, one photo
  per book. Less work, but no wide frame, two steps for old books and slow along a shelf. Not chosen.

## Design

### The screen (both phones)

```
┌──────────────────────────────┐
│          (camera)            │
│   ┌──────────────────────┐   │
│   │ ▌▌▌ ▌▌ ▌▌▌ ▌ ▌▌ ▌▌▌  │   │  ← wide frame, about 86% wide, 3.9:1
│   └──────────────────────┘   │
│  Point at the barcode or the │
│  printed ISBN                │
├──────────────────────────────┤
│ ✓ Ensaio sobre a Cegueira    │
│ ✓ Solaris                    │
│ ? ISBN 972-0-04714-3  [Add]  │  ← read from text
│                     [Done]   │
└──────────────────────────────┘
```

- Only the frame's part of each picture is read (the test page's crop: the frame's share of the shown picture).
- The same ISBN read again within a few seconds is ignored (no duplicates while the book is still in view).
- A short vibration/sound on a barcode read is the builder's call (Android has the platform's; on the iPhone the
  Vibration API does nothing).

### Android

- A new camera view (CameraX `Preview` + `ImageAnalysis`) with the frame drawn over it.
- Each analysed picture: ML Kit barcode scanning (formats EAN-13) first; when none is found, ML Kit text recognition
  on the frame's part, then the shared ISBN finder.
- It feeds the existing batch scan flow (`BatchScanViewModel`: lookup, Added / AlreadyHave / NotFound / Undo, To read
  or To buy, onto a shelf): the list and its actions stay as they are; the scanner replaces Google's scanner UI there.
  The single "Scan a barcode" entry opens the same screen (stopping after one book is the user's choice).
- Camera permission asked on first open; if refused, the screen says so and offers the old Google scanner (barcodes
  only) so scanning never becomes impossible.

### iPhone / website

- A new page (route) reached from Add: the camera screen above, with the list of found books added through the
  same lookup and store as the Add page (`lookup.lookupIsbn`, existing "already in your library" rule).
- Libraries are loaded only when the scanner opens (code splitting), so the rest of the site stays as light as now:
  `@zxing/library` and `tesseract.js` from npm. The builder decides where Tesseract's worker, core and English data
  come from (the default CDN, as in the test, or files served with the site); either way they are cached after the
  first use.
- **Scanning onto a physical shelf (user's decision, as on Android).** A shelf's page gets a "Scan books" button that
  opens the same scanner for that shelf. Each book read goes on the shelf at its right end, left to right in the order
  scanned (`placeAtEnd`): a new book is added and placed; a book already in the library is moved to this shelf
  ("Placed", with Undo putting it back where it was, place and status); a book already on this shelf stays where it
  is ("Already on this shelf"). These are the outcomes of Android's `BatchScanViewModel` with a shelf; the website
  follows them one for one.
- Desktop browsers with a camera work too; without a camera the page says so and points to typing the ISBN.

### Cover mode (user's request: vintage and clothbound books with no barcode and no printed ISBN)

What matters (user's answer): getting the book in quickly with its cover photo and the title and author read off it,
even when no catalogue knows it; the exact catalogue edition is secondary.

- A switch at the top of the scanner, **ISBN | Cover**. In Cover mode the frame becomes book-shaped (2:3, portrait)
  and a shutter button takes one photo (no continuous reading).
- The photo is read on the phone (Android: the ML Kit text recognition already used; iPhone/website: Tesseract with
  English and Portuguese data, no digit whitelist). The largest line of text is proposed as the title, a name-like
  line as the author; both appear in fields the user corrects.
- **Add** saves the book with that title and author, no ISBN, and the photo cropped to the frame as its cover photo
  (the same photo-cover path as today: a local cover on Android, `uploadCover` on the website). It joins the scan list
  with Undo; in a shelf scan it is placed at the shelf's end like a scanned book.
- A book with the same title and author already in the library shows "In your library" (in a shelf scan: offered to
  be moved to this shelf), using the app's existing title/author keys.
- A quiet catalogue check (my call): the title and author are searched as the Add page searches; only a match on the
  same title and first author shows one line, "Found: <publisher>, <year> · Use details", which fills publisher,
  year and ISBN. The photo stays the cover. Ignoring it changes nothing.
- No picture matching (it would need paid services).

### ISBN keypad (user's request: "Enter ISBN manually" with a 978- quick fill)

- An **Enter ISBN manually** button in the scanner (both modes) opens a keypad sheet drawn by the app, instead of the
  phone's keyboard (the iPhone's number pad has no X, and neither has prefix keys).
- Keys: 1–9, X, 0, ⌫, plus **978-** and **979-**, which fill the prefix in one tap (replacing a prefix already typed).
  X is accepted only as the last character of a 10-character ISBN.
- The number shows in groups as typed (`978 972 004714 4`). When the length is complete (13 starting 978/979, or 10),
  the check digit is tested: right shows ✓ and enables **Look up**; wrong says "The last digit doesn't match. Check
  the number." and isn't looked up.
- Looked up exactly like a scanned ISBN: it joins the list, or goes on the shelf in a shelf scan.

### Shared ISBN finder

One rule on both: in the read text, take runs of digits, X, hyphens and spaces; inside each, the first 13 digits
starting 978/979 with a right check digit, else 10 characters (last may be X) with a right check digit. Letter O read
as 0. Kotlin and TypeScript copies with the same test cases (valid and invalid ISBN-13, ISBN-10 with X, a price code
after the ISBN, noise around it).

## Tests

- The ISBN finder (both languages), the frame crop arithmetic, duplicate suppression.
- Android: the scanner feeding the batch flow (fake reader), permission refused → fallback.
- Website: the scan page with a fake camera/reader: barcode adds, printed ISBN waits for Add, owned book says so.
- Keypad: prefix fill and replace, X only last, grouping, check digit right/wrong, Look up only when right.
- Cover mode: the title/author guess from read lines (largest line, name-like line), adding with the photo as cover,
  the owned-book rule, the catalogue line only on a same title and first author.
- Real devices: the user on the Samsung and the iPhone (as the test page did).

## Calls made in writing this (for the user to check)

- The website's scan list mirrors Android's batch scan: a To read / To buy choice for what is added, and Undo per
  book.
- Refused camera on Android falls back to Google's scanner (barcodes only) instead of a dead end.

## Left to the builder

Frame size details, timings between readings, the exact Android/web component structure, where Tesseract's files
are served from, sound/vibration, and the copy of hints and errors (in the app's usual voice).
