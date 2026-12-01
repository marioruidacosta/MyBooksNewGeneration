# New in Portugal, on the website

## Why

The Android app's New in Portugal (each month's new books from the National Library) isn't on the website, so it isn't on the iPhone. The lists already exist: a nightly job publishes them on GitHub Pages.

## Goals

- Find something worth adding in as few taps as possible, on the iPhone and on a computer.
- The same lists, genres, shops, "For you" rule and adding as Android's.

## Non-goals

- Notifications; saved copies for offline; counted lists of authors and publishers (search covers them); any change to Android, the nightly job, the server or the database.

## Anti-goals

- Adding a book twice, or adding one the library has.
- A thousand covers loaded at once, or seven months downloaded when one is enough.
- Anything of the library leaving the browser: only public files are read, and a book's ISBN is looked up as Add a book does.

## Constraints

- Free. Files: `https://marioruidacosta.github.io/MyBooks/releases/index.json` and `<YYYY-MM>.json` (about 1,000 books, 400 KB; readable from any site, cached 10 minutes by the host). Almost all books have a cover at `rnod.bnportugal.gov.pt`; the Library's own page is an `http://id.bnportugal.gov.pt/…` address.
- The files are checked as they are read: a book without an id, ISBN or title is left out; covers and links are shown only when `https:` (and the Library's `http://id.bnportugal.gov.pt/` page); an unknown genre is Other.

## Approaches

- **A. Android's screens, one for one.** Familiar; three taps to a book, mostly empty on a computer.
- **B. One page with filters.** Covers at once, one search. **Chosen by the user.**
- **C. B plus the author and publisher lists.** A third more work for lists search replaces.

## Design

    New in Portugal
    Books added to Portugal's National Bibliography (legal deposit) that month.
    [Nov 2026 v] [All genres v] [Title v]   ( ) All months
    [Search title, author or publisher   ]
    ( For you · 4 )
    1,039 books
    [cover] Title
            Author · Publisher
            [To read] [To buy]            or  In your library · To read  [Open]
    ...
    [Show more]

1. **Where:** its own page (`/releases`), **New in Portugal** in the header's links and the phone's More, after Book news.
2. **Months:** newest first, as "November 2026" ("(so far)" for one in progress). A month with no books yet isn't listed (December 2026 is empty today). It opens on the newest, or the one left chosen. **All months** downloads the rest one by one ("Loading 3 of 6 months…") and says which couldn't be loaded.
3. **Filters:** genre (only those in what is shown, in Android's order and words, with counts); search, where every word must be in the title, authors, translators or publisher, capitals and accents aside; **For you**, shown with its count when there are any: by the first author of a book in the library, or from a publisher with three or more of the library's books, leaving out books the library has (Android's rule). Sort by Title, Author (by surname) or Publisher, Android's order.
4. **Kept** for the visit, per account, as the library page's filters: month, All months, genre, search, For you and sort. Forgotten on sign-out.
5. **List:** 40 at a time with **Show more**; covers load as they come into view, without telling the host the page; no cover shows the app's title cover.
6. **To read / To buy** adds the book at once (title, authors in the library's spelling, ISBN, publisher, year), with Undo; its cover, description and what else is missing are then looked up by ISBN and fill only what is empty. The row then says "In your library · To read" with **Open**. A book the library has (same ISBN, as on Android) says so from the start. One with the same title and first author is another edition or volume (the lists carry no volume numbers): "You have this title · To read" with Open, and it can still be added. (Changed after the final review: "title and first author" counted as owned made other volumes impossible to add.)
7. **A book's details** (tapping its cover or title): a dialog with the larger cover, publisher, place and year, translators, ISBN, the description when a source has one, To read / To buy or Open, **Where to buy** (Bertrand, Almedina, Wook, Fnac, searched by ISBN, in a new tab) and **View at the National Library**.
8. **When it can't load:** "New in Portugal couldn't be loaded." with **Retry**; offline, "You're offline." added before it. What is loaded stays for the visit.

## Left to the builder

File structure, layout at each width, and how the page is loaded (on demand, as the other pages). Copy in quotes or bold is fixed.

## My calls, for checking

1. A month with no books isn't offered.
2. Adding from the list is immediate, with Undo, rather than asking.
3. Search looks in translators too.
4. Filters last for the visit, not longer.
