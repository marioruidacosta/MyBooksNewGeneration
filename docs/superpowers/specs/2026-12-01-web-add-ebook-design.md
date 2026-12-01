# Add an ebook, on the website

## Why

The Android app's Add has "Add an ebook". The website can only add a file to a book that is already there, from its page.

## Goals

- Add a book gets a third option, **Add an ebook**, after Enter ISBN manually, working as Android's.
- The Paper | Ebook choice is as wide as **Suggest to a friend**.

## Non-goals

PDF, MOBI and `.acsm` files; covers from the file; adding from a browser tab; syncing files.

## Anti-goals

- A book created, changed or taken off its shelf when its file couldn't be kept.
- Anything of the file leaving the phone.

## Approaches

- **Read the few small files an EPUB describes itself with** (`META-INF/container.xml`, the package document, `encryption.xml`, `rights.xml`), straight from the zip, with `fflate` (already used) and the browser's XML reader. **Chosen.**
- The vendored foliate-js: first proposed. It doesn't tell protected files, and its zip code can't run in our tests.
- A server: would upload the book.

## Design

1. **Pick** an EPUB (installed app only). It is checked as today (a whole zip with `META-INF/container.xml`), and its title, authors and ISBN are read as Android reads them: first `title`; every `creator`, "Queirós, Eça de" turned round; the first `identifier` that is a valid ISBN. A part over 2 MB unpacked is not read. No title: the file name ("Os_Maias.epub" gives "Os Maias"), else "Untitled".
2. **Shown:** title, authors, and "New book" or "Already in To read" (its status). The library's copy is found by ISBN, then by title and first author.
3. **Read now** keeps the file and opens the reader; a new, To read or To buy book moves to Reading. **Add to To read** (for a book already there: **Add the file to this book**) keeps the file and leaves its status. Then "Added <title>." with **Open it**.
4. **Asked first:** a paper book (chosen Paper, or on a shelf and not an ebook): "This is a paper book. Adding the file makes it an ebook and takes it off its shelf." A book with a file here: "This book already has an ebook file here. Replace it?"
5. **Not kept:** Adobe DRM (`rights.xml`, or an Adobe algorithm in `encryption.xml`): "This book is protected with Adobe DRM. Read it in Adobe Digital Editions." Other protection: "This file is protected and can't be opened." Font obfuscation is not protection. Not an EPUB: "That file isn't an EPUB." The same checks apply to Add ebook and Replace on a book's page.
6. **If the file can't be kept:** "Couldn't keep the ebook (…)."; a book created for it goes, and an existing one is as it was (choice and shelf).
7. **Browser tab:** the button is disabled, with "Add ebooks in the MyBooks app on your phone".
8. **Width:** the Paper | Ebook choice fills its panel, as Suggest to a friend does.

## Left to the builder

File structure and layout. Copy in quotes or bold is fixed.
