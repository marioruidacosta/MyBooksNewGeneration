# Edition, translator and exact Google ISBN answers: implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix wrong books from Google Books ISBN lookups, and record each book's printed edition and translator on both apps, filled once from PORBASE.

**Architecture:**
- Google results are kept only when they list the ISBN.
- PORBASE's UNIMARC record gives `edition` (205 $a) and translators (7xx with $4 730), next to today's Dublin Core request.
- The two fields travel like `series`: Room v10, sync columns, backups, the edit screen and the book page.
- Android fills them once per library.

**Tech Stack:** KMP/Room/Ktor (Android), React/Vitest (website), Deno Edge Function, Postgres migration.

**Spec:** `docs/superpowers/specs/2026-11-29-edition-translator-design.md`

## Global Constraints

- `edition` ≤ 100 characters, `translator` ≤ 200 characters; empty text is stored as null.
- Lookups fill only empty fields; nothing overwrites a value the user has.
- Production changes (the SQL migration and the Edge Function deploy) only with the owner's OK, the migration before any app that sends the fields.

## Review Focus

- A Google answer whose only matching ISBN is an ISBN-10 is still kept (as 13 digits).
- An older backup without the fields restores with them null.
- A synced row from an older app (no `edition` key) leaves the local values untouched.
- The UNIMARC request failing still returns the book from Dublin Core.
- The one-time fill never touches a book whose fields are already set, and never re-runs once done.

---

### Task 1: Google Books keeps only a result with the ISBN (both apps)

- **Files:** `shared/.../lookup/GoogleBooksClient.kt` (+ test), `web/src/add/lookup.ts` (+ test).
- **Test:** `aResultWithoutTheIsbnIsNotTheBook` (only a hit carrying another ISBN gives NotFound); `theResultWithTheIsbnIsKeptWhenNotFirst`; `anIsbn10IdentifierCounts`. Web: the same three on `createLookup(...).lookupIsbn`.
- **Code:**
  - Kotlin: parse `industryIdentifiers` and pick the first item whose ISBN-13 or ISBN-10 normalizes (`Isbn.normalize`) to the asked ISBN.
  - Web: from `api.google('isbn:…')`, take the first result where `isbn === asked`. `fromFunction` already normalizes.

### Task 2: PORBASE edition and translators (Android client and Edge Function)

- **Files:** `BnpClient.kt` (+ test, UNIMARC fixture); `supabase/functions/lookup/bnp.ts`, `handler.ts` (+ `lookup_test.ts`, fixture).
- **Test:** `editionAndTranslatorsFromUnimarc` (fixture from 9789722370769: "1ª ed", "Tânia Ganho"); `aFailedUnimarcRequestStillFindsTheBook`; `severalTranslatorsAreJoined`.
- **Code:**
  - `parseUnimarc(xml): Pair<String?, List<String>>`: 205 $a, and each 7xx with $4 730 as "$b $a" (cleanText).
  - `BnpClient.lookup` asks for both records with `async`; `lookupEdition(isbn)` does UNIMARC alone, for Task 5.

### Task 3: The fields on Android

- **Files:**
  - `Book.kt`, `BookEntity.kt`, `AppDatabase.kt` (`MIGRATION_9_10`, schema `10.json`).
  - `SyncCodec.kt`, `BackupSerializer.kt`, `BookRepository.kt` (sanitize, merge, pick).
  - `EditBookViewModel.kt` / `EditBookScreen.kt`, `BookDetailScreen.kt`.
- **Test:** a migration test (9→10 keeps rows; new columns null); codec round trip; backup round trip plus an old backup without the fields; edit fill-from-lookup fills only empty fields; repository trims and limits.

### Task 4: The fields on the website, and the server column

- **Files:**
  - `sync/model.ts`, `codec.ts`, `limits.ts`, `io/backup.ts`, `tidy/fillEmpty.ts`, `tidy/mergeBooks.ts`.
  - `add/lookup.ts` (`Found.edition`, `Found.translators`), `add/addBook.ts`, `book/BookPage.tsx`, `preview.tsx`.
  - `supabase/migrations/2026112901_book_edition_translator.sql`.
- **Test:** codec round trip; backup with and without the fields; `fillEmpty` fills them only when empty; the book page shows and edits them.

### Task 5: One-time PORBASE fill on Android

- **Files:** `shared/.../data/lookup/EditionFill.kt` (+ test), wired in `AppContainer.kt` at start.
- **Test:**
  - `fillsOnlyEmptyFieldsOfBooksWithAnIsbn`;
  - `marksTheLibraryDoneOnlyWhenEveryRequestWasAnswered`;
  - `doesNotRunAgainOnceDone`.
- **Code:** a preferences key per library; the books are saved through the repository so they sync.
