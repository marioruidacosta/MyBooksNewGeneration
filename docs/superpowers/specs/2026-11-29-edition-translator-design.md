# Edition and translator, and exact Google Books ISBN answers

Approved in conversation on 2026-11-29 (short design).

## Why

Scanning showed two lookup problems:
- **Wrong books from ISBN lookups.** Google Books is asked with a search (`q=isbn:<isbn>`), and the first result is kept. In 30 of 216 answers for the library's 304 ISBNs, that first result does not carry the ISBN: it is another edition ("El capote" for "O Capote") or another book by the same author ("Memória de elefante" for "A morte de Carlos Gardel").
- **No edition details.** The apps keep the ISBN, publisher and year, but not the printed edition ("3.ª edição") or the translator. The owner wants both recorded.

## Goals

- **Google Books:** an ISBN lookup keeps only a Google result that lists that ISBN (ISBN-13, or ISBN-10 as 13 digits), from any of its results. Without one, Google counts as "not found" and the chain goes on. This applies to both apps.
- **Two new book fields, on Android and the website:**
  - `edition`: the edition as printed, free text, at most 100 characters.
  - `translator`: names, comma-separated, at most 200 characters.
- **The fields work everywhere a book field does:** they sync, go into backups, are edited on the edit screen and shown on the book page.
- **Lookups fill the fields** only when they are empty, as with the other fields.
- **One-time fill:** the books in the library get their edition and translator filled in once from PORBASE.

## Non-goals

- Matching other editions of a book you own ("you have another edition").
- Searching by translator.
- Adding the fields to the Goodreads import.

## Source

PORBASE's UNIMARC record (`https://urn.porbase.org/isbn/unimarc/xml?id=<isbn>`):
- **Edition:** field `205 $a` ("1ª ed", "2ª ed", "1ª reimp"). 109 of the library's 133 PORBASE records have it.
- **Translators:** every `7xx` field with role `$4 730`, as "`$b` `$a`" ("Tânia Ganho"). 88 records have one; 21 have several.

The Dublin Core record (used today) has the edition, but not people's roles, so the translator can't be told apart from an illustrator there. Google Books and Open Library give neither field.

## Approaches

1. **Read edition and translator from a second PORBASE request (UNIMARC), alongside today's Dublin Core one.** Chosen: the existing, tested Dublin Core parsing stays as is. If the UNIMARC request fails, the book is still found, just without these two fields.
2. Replace the Dublin Core parsing with UNIMARC entirely. One request, but it rewrites working code (title sort marks, cover link, pages) for no gain to the user.
3. Guess the translator from Dublin Core contributors when the record gives an original title. Wrong whenever a translated book also has an illustrator or a preface writer.

## Decisions (builder's calls)

- **Android:** `BnpClient` asks for both records at once; `Book` gains `edition` and `translator`. Database v10 adds two columns. Sync field names are `edition` and `translator`.
- **Server:** `library_books` gains `edition text check (char_length(edition) <= 100)` and `translator text check (char_length(translator) <= 200)`.
  - Only new columns: `_merge_row` and `sync_pull` read the table's columns.
  - Older app versions ignore the fields and never clear them, because a field they don't send is kept.
  - The column migration goes to production before an app that sends the fields. That needs the owner's OK.
- **Website:** the `lookup` Edge Function's BNP answer gains `edition` and `translators`, which needs a deploy (owner's OK). The website's `Book` model, codec, limits, backup, `fillEmpty`, book page fields and the merge-books labels all gain the two fields.
- **One-time fill on Android only:** the library syncs, so the website gets the values from the phone.
  - It runs once per library, in the background, after the app starts. It goes one PORBASE request at a time, for books with an ISBN and an empty edition or translator, and fills only empty fields through the repository, so the values sync.
  - A library is marked done only when every request was answered. If the run is cut short or PORBASE can't be reached, it runs again at the next start.
- **Book page:** the edition is shown next to the publisher and year; the translator as "Translated by …".
