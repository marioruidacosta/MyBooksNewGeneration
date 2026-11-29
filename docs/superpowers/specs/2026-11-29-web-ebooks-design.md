# Ebooks on the website (read on the iPhone): design

Approved in conversation with the user on 2026-11-29; written up for the plan.

## Intent and the why

The Android app reads EPUB and PDF books (Readium, `androidReader`); the files stay on the phone and only a line about
each one ("file.epub, EPUB, 1.2 MB") and its reading state sync to the account. The website shows that line ("Ebook on
a phone") and nothing more. The user reads on the iPhone too, where MyBooks is the website installed on the home
screen, and wants to read ebooks there. On the website in an ordinary browser (a computer), a book with an ebook is
managed like any other book; reading is not the point there.

## Goals

1. **Add an ebook on the iPhone.** In the installed app, a book's page offers **Add ebook** (an EPUB picked with the
   iPhone's file picker, e.g. from iCloud Drive or Files). The file is kept on the iPhone only, in the browser's own
   storage (IndexedDB, as the offline library). **Replace** and **Remove** are offered once a book has one.
2. **Read it on the iPhone.** **Read** opens a full-screen reader:
   - pages turned by tapping or swiping the edges; a tap in the middle shows and hides the controls;
   - the table of contents;
   - text size, and page colours (light, sepia, dark);
   - where you are (chapter, and how far through the book);
   - **bookmarks**: add one at the current page, list them, go to one, delete one;
   - **highlights**: select text, Highlight; the highlight is shown on the page when the book is reopened.
   - It reopens where it was last closed.
3. **Local only.** The ebook file, the place in it, bookmarks and highlight positions stay on the iPhone and never
   sync. The iPhone writes nothing to the account's `ebooks` or `bookmarks` tables (those stay the Samsung's).
4. **In a browser tab** (not the installed app): the book page shows the ebook as today ("Ebook on a phone", from the
   Samsung's synced line) and a **Read** button that is disabled, with "Read it in the MyBooks app on your phone".
   There is no Add ebook there.
5. **Keeping the files:** the app asks the browser to keep its storage (`navigator.storage.persist()`). If the app
   is deleted from the home screen or iOS clears its data, its ebooks are gone and are added again; the book page
   says when a book's file is missing.

## Non-goals

- No syncing of files, places, bookmarks or highlight positions between devices (the user's call).
- The Samsung's 8 EPUBs don't move by themselves: the user adds a file on the iPhone once per book.
- EPUB only: no PDF and no "Free classics" on the website for now.
- No reading in a browser tab on a computer.
- No search inside the book.

## Anti-goals

- Losing or corrupting the synced library (books, quotes) because of the reader: the reader only reads the file and
  writes what is listed under "What syncs".
- Changing what the Samsung shows or stores for its ebooks.

## What syncs (my calls; the user may correct)

- **Highlights become quotes**, as on Android: Highlight saves the selected text as a quote of the book (quotes sync,
  so it shows on the website and on the Samsung). Its place in the ebook is kept on the iPhone only, so the quote
  syncs without a position and the Samsung shows it as a plain quote.
- **The book's progress** (the percentage the library shows, as the Android reader updates it) follows the reader:
  it is the book's progress, not the ebook's place. The exact place stays on the iPhone.

## Constraints

- Free and open-source only. No server work: nothing new in Supabase.
- Works in Safari on the iPhone as an installed web app (standalone display mode, detected as `InstallHint` does).
- The site works offline today (service worker): the reader works offline too, and its code is precached like the
  rest of the app.
- An EPUB is untrusted content: its scripts never run, and it can't reach the app's storage or the network.
- The reader's code loads only when a book is opened, so the site doesn't get slower for everyone.
- The quote length limit and the existing quote fields apply to highlights.

## Approaches

- **foliate-js (chosen):** the engine behind the Foliate e-reader, MIT licence; paginates well on phones, handles
  EPUB 2 and 3, has CFI positions, a table of contents and highlight overlays. It is not published as a package: its
  source is vendored into the repo at a pinned commit, with its licence.
- **epub.js:** best known, but barely maintained and with known pagination problems in Safari, the one place it
  would run. Dropped.
- **Readium's web toolkit:** same family as the Android reader; its gain (sharing the reading place with Android) is
  not wanted, and it is heavier and young. Dropped.

## Settled in the builder check (my calls)

- Opening a book in the reader doesn't change its status (To read stays To read until the reader says otherwise), as
  on Android.
- A quote made from a highlight has no page number (an ebook has no printed pages); it can be edited like any quote.
- A book deleted from the library has its ebook file and local reading data deleted from the iPhone too.
- If the browser refuses to keep the storage, reading still works; nothing more is said unless a file goes missing.
- Removing a highlight removes its place on the iPhone; the quote stays, and is deleted from the quotes list if
  wanted.

## Left to the builder

- The IndexedDB layout for files, places, bookmarks and highlight positions (keyed by the book's id).
- The reader's exact controls and how they look, within the site's themes.
- How a missing file (storage cleared) is noticed and shown.
- How foliate-js is vendored and kept out of the main bundle (lazy import), and how its files are precached.
