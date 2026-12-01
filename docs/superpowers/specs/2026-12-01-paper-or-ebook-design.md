# Paper or ebook, lending, and smaller website changes

## Why

A book's ebook lives in its own section, apart from "Where it is", although for an ebook that section is where it is. The website lets you type a start date, edits lending as two raw fields, forgets the library's filters when you leave the page, and has a search on Add a book that isn't wanted.

## Goals

- Each book is Paper or Ebook, never both, chosen by hand and the same on every device. A Paper book has no ebook file; an Ebook has no shelf.
- "Where it is" holds either the shelf or the ebook's options, in both apps.
- On the website: Started is shown and not edited; lending works as in the Android app; the library's filters last; Add a book has no search box.

## Non-goals

- Return dates and a lending history. Neither app stores a return date; Returned clears who has the book and since when.
- Syncing ebook files, places, bookmarks or highlights.
- Editing the start date in the Android app (it stays as it is there).

## Anti-goals

- An ebook file deleted without the user having been asked.
- A book losing its shelf or its file without the user being told, or without Undo for the shelf.

## Constraints

- Free services only. The server column goes in before the website that writes it. Applying a migration to the live database needs the user's OK at that time.
- Older app versions keep syncing. They don't know the field, so they never change it.

## Approaches

How the apps know a book is an ebook:

- **A. A file makes it an ebook.** No database change. But a file added on the iPhone doesn't sync, so other devices would still offer a shelf.
- **B. Paper or Ebook, chosen for each book and synced.** Every device agrees, even before a file is added. Costs a column in both databases. **Chosen by the user.**

## Design

### 1. The field

- `medium` on a book: `PAPER`, `EBOOK`, or nothing (never chosen).
  - Server: `library_books.medium text check (medium in ('PAPER', 'EBOOK'))`, a new column only, as for edition and translator.
  - Android: a Room column (schema 11), in the domain model, sync codec, backup, and edit/merge code paths that list every book field.
  - Website: model, codec, backup, merge, and import, the same way. The shared sync fixture (`sync-rows.json`) covers it on both sides. An unknown value reads as nothing.
- **Whether a book is an ebook** (one rule, the same in both apps):
  1. `medium`, when chosen.
  2. Otherwise Ebook when the book has an ebook record (on the website, also when this device keeps a file for it); else Paper.

  So existing books need no conversion. One that has both a shelf and an ebook record shows as Ebook. Nothing of it is deleted until the user chooses: choosing Paper asks about the file and brings the shelf back.
- **Adding an ebook file** always sets `EBOOK`. On the book's page it is only offered for an Ebook. Android's other ways in (a file opened or shared with MyBooks, Free classics) can meet a Paper book. If it was chosen as Paper or is on a shelf they say "This is a paper book. Adding the file makes it an ebook and takes it off its shelf." and only go on when confirmed; otherwise it simply becomes an ebook. A file the installed website app already keeps, for a book never chosen, sets `EBOOK` once the library has loaded.
- **Shelves take Paper only.** Ebooks are left out of the lists of books to place and of "Books without a place", and an ebook with a shelf value left over is not drawn on that shelf. A shelf scan that meets an ebook says "This is an ebook. Change it to Paper on its page first." and changes nothing.

### 2. Where it is (both apps)

    Where it is
    ( Paper | Ebook )
    Paper:  as today: Put on a shelf, or the shelf, Move, Take off the shelf
    Ebook:  Ensaio.epub · 1.2 MB
            [ Read ] [ Replace ] [ Remove ]      or  [ Add ebook ]

- **Choosing Ebook** writes `EBOOK` and takes the book off its shelf, with Undo ("Taken off the shelf") putting back both the shelf and the former choice. Then Add ebook is there.
- **Choosing Paper** writes `PAPER`. It always asks first, as a file on the iPhone is not known elsewhere: "Change to Paper? Any ebook file of this book is removed from all your devices, with your place and bookmarks. Quotes stay." Cancel leaves it an Ebook. Confirmed, the file, place, bookmarks and highlights' places on this device go, and so does the synced record.
- **Other devices** do the same when they learn of the choice. Only a book whose merged `medium` is `PAPER` (chosen, never just assumed) after a completed sync loses its file, so a later Add ebook on another device wins over an earlier Paper.
- **Two copies of a book becoming one** (duplicates merged, import, first sign-in, moving libraries) is nobody's choice of Paper: the result is Ebook if either copy is, Paper only if both are, else not chosen. Restoring a backup keeps the choice the book here already has.
- **Remove** takes the file away and leaves the book an Ebook, with Add ebook.
- **To buy:** no section, as today, unless this device has an ebook file for the book. Then only the ebook's options show, without the choice.
- **Website, browser tab, Ebook:** "On a phone: …" when there is a synced record, Read disabled, and "Read it in the MyBooks app on your phone". No Add, Replace or Remove.
- **Website, installed app:** Add, Read, Replace, Remove (with its question), and the errors, as in today's Ebook section.
- **Android:** Read, Replace (new; opens the same file picker and the same "starts from the beginning" question as adding) and Remove (today's question). "Ebook on another device" with Add it here, and "Ebook file not on this phone" with Add it again, stay. Where there is no physical library the section still shows the choice and the ebook's options; where there is no reader, no ebook options.
- **Gone:** the website's Ebook section and the summary's "Ebook: …" line; Android's Ebook card and the separate Read button.

### 3. Started (website)

The Reading section shows "Started on 3 Nov 2026", or "Start date not set". It is not a field. Status changes set it as they already do: moving to Reading sets today unless there is a start already. Finished stays editable.

### 4. Lending (website), as in the Android app

- At home: a **Lend this book** button, opening a dialog with Lent to (100 characters at most) and the date, today unless changed. Lend is disabled while the name is blank.
- Lent: "Lent to Ana since 3 Nov 2026" and **Returned**, which clears the name and the date.
- Shown unless the book is To buy and not lent. The library's bulk lending is unchanged.

### 5. The library's filters (website)

Search text, status, tag, lent and sort order are kept while the tab or installed app stays open, so they are there after any other page or a reload. Kept per account in session storage and cleared on sign-out. A kept tag no book has any more is dropped. Unreadable or missing storage means no filters.

### 6. Add a book (website)

The search box goes. Scan, Enter ISBN manually and Paste ISBNs stay. The keypad's ISBN, and one handed over by Ctrl K or the scanner, is looked up and its result shown as today. So a book without an ISBN is added by scanning its cover or by import.

## Left to the builder

Names, layout of the choice (a two-part control that a screen reader announces as a choice of one), and file structure. Copy above in quotes or bold is fixed.

## My calls, for checking

1. Choosing Paper removes the file as part of the change, after asking, on every device.
2. Choosing Ebook takes the book off the shelf (with Undo).
3. An existing book with both a shelf and an ebook record shows as Ebook until chosen; nothing is deleted.
4. Sort order is kept with the filters; chosen rows are not.
