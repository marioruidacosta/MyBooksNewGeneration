# Book Clubs, Part 1: Clubs, Suggestions, Progress. Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Friends start a private club, suggest books, and see how far each member is in the book the organiser started, the same on Android and the website.

**Architecture:** One migration adds five closed tables and the functions that use them, notes included, so the owner applies it once. The club page is one server call returning JSON; member progress is worked out on the server from each member's own library copy. The website gets `web/src/clubs/`; Android gets a `ClubsService` in the shared code and screens under `ui/social/clubs`.

**Tech Stack:** Postgres (Supabase) with pgTAP; React + TypeScript + Vitest; Kotlin Multiplatform, Compose, Robolectric.

**Spec:** `docs/superpowers/specs/2026-12-26-book-clubs-design.md` (approved 2026-12-26). Part 2 (notes, replies, reporting them, notifications in the apps) gets its own plan.

## Global Constraints

- Club name 1 to 60 characters. At most 15 people per club, open invitations included; 20 clubs per person; 50 open suggestions per club; 100 notes and replies per person per day; notes and replies up to 1000 characters.
- Members come from the organiser's friends only, and nobody blocked either way. No invitation link, public clubs, votes, meeting dates or feed entries.
- Only the organiser chooses and starts a book. Any member, the organiser included, can suggest one. A club needs no book.
- A declined friend can be invited again after 30 days.
- A hidden note's text and writer never leave the server; only its percentage does.
- No existing table, function or feed kind changes its answer. The installed apps keep working. (`reports` gets two columns that may stay empty.)
- Every function: `security definer set search_path = public, pg_temp`, revoked from `public, anon`, granted to `authenticated`. The tables are revoked from everyone. Error codes: `22023` invalid, `P0002` not available, `P0429` over a limit.
- A club that doesn't exist and one the caller isn't in give the same answer: `P0002`.
- Clubs need a connection and store nothing on the device.
- Android and the website use the texts in "Texts" below, letter for letter.
- Part 1 shows nothing about notes: no Notes section, no "Delete my notes too", no notification switch.
- Gradle: `./gradlew --max-workers=1 -Dorg.gradle.jvmargs=-Xmx2g -Pkotlin.compiler.execution.strategy=in-process <tasks>`, one run at a time, never beside the website's checks. No Android lint on this PC; GitHub runs it.
- The database tests run only on GitHub, so their first run is when the branch is pushed.

## Decided here

The design left these open. They are here to be checked.

- **Suggestions of someone who leaves stay**, with their name. Deleting the account removes them.
- **A started book no longer says who suggested it.** Deleting that person's account then can't remove the club's current or earlier book.
- **Blocked pairs read "Not shown"** in each other's progress, the same words as for a private book, so that a block isn't given away.
- **Suggesting the book being read, or one already suggested, adds nothing** and says "It's already on the list". An earlier book can be suggested again.
- **The organiser can take back an open invitation.** A removed member can be invited again at once.
- **A wrong match can be corrected:** the member's own row keeps "Use another copy" after a copy was found.
- **"Show my progress" can be undone** with "Hide my progress".
- **Saving first waits at most 5 seconds.** After that the club page opens with what the server has.

## Review Focus

1. **The library can't be saved quickly, or at all, when a club page opens** (slow network): the page still opens within 5 seconds of waiting (Tasks 4 and 7).
2. **The member adds the book and the club asks for it before the server has it:** the page says the library isn't saved online yet and offers to try again; it never says the club is gone (Tasks 4 and 7).
3. **The member was removed, or the club closed, while the page is open:** a tap loads the page again, which says "This club isn't available" and leads back to Community. A suggestion someone else just removed must not say that (Tasks 5, 7 and 8).
4. **Two people act at once:** two members suggest the same book, or the organiser taps Start twice. One row, one reading, no error (Task 1).
5. **The finish date near midnight or in another time zone:** 31 January is shown as 31 January everywhere (Tasks 3 and 6).

## Texts

| Where | Text |
|---|---|
| Section, nothing yet | "Read a book together with friends and see how far each one is." + button "Start a club" |
| Club row | "<book> · <own progress>"; only "<book>" until the reader has opened it; or "No book being read now" |
| Invitation | "<name> invited you to <club>" (inviter gone: "You're invited to <club>"), "Members will see your progress on the books the club reads.", "Join", "No thanks" |
| Progress | "Not started", "47%", "Reading" (no percentage known), "Finished", "Stopped at 40%", "Stopped" (none known), "Hasn't opened it yet", "Not shown" |
| Page, reading | "Finish by 31 January" (with the year when it isn't this year), "Members see your progress on this book." |
| Page, no book | "No book being read now"; "Members can suggest books. <organiser> chooses when to start." (to the organiser: "Members can suggest books. You choose when to start.") |
| No copy | "This book isn't in your library.", "Add to my library", "Choose my copy" |
| Private book | "You marked this book \"Don't share\", so members don't see your progress.", "Show my progress" |
| Start over a current book | "<book> moves to Earlier books. Start <new book>?" |
| Finish without starting another | "<book> moves to Earlier books. The club will have no book until you start one." |
| Close club | "This deletes the club for everyone. It can't be undone." |
| Leave | "You stop seeing the club, and members stop seeing your progress." Organiser with others: + "<longest-standing member> becomes the organiser." Alone: "You're the only member, so the club is deleted." |
| Invited | "Invitation sent" / "<n> invitations sent"; fewer than asked: + "Some friends couldn't be invited." |
| Limits | "A club has at most 15 people, open invitations included." · "You can be in up to 20 clubs." · "The club already has 50 suggestions." |
| Not available | "This club isn't available." |
| Changed by someone else | "The club changed. Here is how it is now." |
| Suggestions | "suggested by <name>", "suggested by you" (blocked: nothing), "Remove"; already there: "It's already on the list" |
| Copy not on the server | "Your library isn't saved online yet. Try again in a moment." |

## Files

| File | Job |
|---|---|
| `supabase/migrations/2026122603_book_clubs.sql` | Tables, helpers, every function, notes included |
| `supabase/tests/book_clubs_test.sql`, `book_club_notes_test.sql` | Their rules |
| `web/src/clubs/model.ts`, `text.ts`, `api.ts` | Types; the texts above; server calls and error messages |
| `web/src/clubs/openClub.ts` | Save, load the page, find and link the copy |
| `web/src/clubs/ClubsSection.tsx`, `StartClub.tsx` | The section on Community; name and friends |
| `web/src/clubs/ClubPage.tsx`, `ClubDialogs.tsx`, `BookPicker.tsx` | The page; its dialogs; library and search in one list |
| `web/src/community/FriendPicker.tsx` | The friends list with ticks, taken out of `SuggestDialog.tsx` and used by both |
| `shared/…/social/model/Clubs.kt`, `social/ClubsService.kt`, `social/ClubText.kt` | The same on Android |
| `shared/…/social/supabase/SupabaseClubs.kt`, `ClubRows.kt` | Server calls and their rows |
| `shared/…/ui/social/clubs/` | `ClubsSection.kt`, `ClubsViewModel.kt`, `StartClubSheet.kt`, `ClubScreen.kt`, `ClubViewModel.kt`, `ClubSheets.kt`, `BookPicker.kt` |
| `shared/…/ui/social/FriendPicker.kt` | Taken out of `SuggestBookContent` and used by both |

`shared/…` is `shared/src/commonMain/kotlin/com/mcosta/mybooks`.

---

### Task 1: Database: clubs, members, books, progress

**Files:**
- Create: `supabase/migrations/2026122603_book_clubs.sql`
- Test: `supabase/tests/book_clubs_test.sql` (set up as `book_suggestions_test.sql`: `pg_temp.act_as`, `no_plan()`)

**Interfaces:**
- Consumes: `require_user()`, `are_friends(uuid, uuid)`, `is_blocked_with(uuid)`, `allowed_cover_url(text)`, `_fold(text)`, `library_books`, `library_prefs`.
- Produces, tables:
  - `clubs(id bigint identity, name, created_at)`
  - `club_members(club, person, state 'invited'|'joined'|'declined', organiser boolean, invited_by uuid null, invited_at, joined_at, declined_at)`, key `(club, person)`, unique `(club) where organiser`
  - `club_books(id bigint identity, club, state 'suggested'|'reading'|'earlier', book_key, isbn, title, authors, cover_url, pages, blurb, suggested_by uuid null, finish_by date, added_at, started_at, ended_at)`, unique `(club) where state = 'reading'` and `(club, book_key) where state = 'suggested'`, `suggested_by` set exactly when suggested, limits as in `book_suggestions`
  - `club_readers(book, person, copy_id text null, show_excluded, show_all_notes, opened_at, seen_at, seen_point)`, key `(book, person)`
  - `club_notes(id bigint identity, book, writer, reply_to null, point int 0–100, body, created_at, edited_at)`; a reply has no point of its own
  - Everything of a club goes with it, everything of a person goes with their profile; `invited_by` becomes null. An index on every foreign key.
- Produces, functions:
  - `start_club(p_name text, p_friends uuid[] default '{}') returns bigint`
  - `invite_to_club(p_club bigint, p_friends uuid[]) returns int` (how many were invited)
  - `answer_club_invitation(p_club bigint, p_join boolean) returns void`
  - `rename_club(p_club bigint, p_name text)`, `remove_from_club(p_club bigint, p_person uuid)`, `leave_club(p_club bigint, p_delete_notes boolean default false)`, `close_club(p_club bigint)`: `returns void`
  - `suggest_club_book(p_club bigint, p_book jsonb) returns boolean` (false: already there), `remove_club_suggestion(p_book bigint) returns void`
  - `start_club_book(p_club bigint, p_suggestion bigint default null, p_book jsonb default null, p_finish date default null) returns bigint`
  - `finish_club_book(p_book bigint)`, `set_club_finish_date(p_book bigint, p_finish date)` (null clears it): `returns void`
  - `open_club_book(p_book bigint, p_copy text default null) returns void` (a null copy marks the book as opened and never clears a link), `show_club_progress(p_book bigint, p_show boolean) returns void`
  - `my_clubs() returns jsonb`: `{clubs: [{id, name, members, title, mine}], invitations: [{id, name, members, inviter}]}`
  - `club_page(p_club bigint) returns jsonb`: `{id, name, organiser: bool, members: [{person, state, organiser, progress}], current: {id, book, finish_by, opened, copy, excluded, shown, mine} | null, suggestions: [{id, book, by}], earlier: [{id, book, ended_at}]}`
  - Internal, granted to nobody: `_club_progress(p_book bigint, p_person uuid) returns jsonb`, `_club_book_key(p_isbn text, p_title text, p_authors text) returns text`, `_require_member(p_club bigint, p_organiser boolean default false) returns uuid`

  `current.copy` is null when there is no linked copy, or the linked one is missing or deleted on the server.

  In the JSON, `person` is `{id, username, display_name, avatar_path}`, `book` is `{isbn, title, authors, cover_url, pages, blurb}`, and `progress`/`mine` is `{kind, percent}` with kind `unopened | hidden | not_started | reading | finished | stopped`.

- [ ] **Step 1: Write the failing tests.** The whole file is one transaction, so `now()` never moves: where order matters, the test sets `joined_at`, `ended_at`, `declined_at` or `seen_at` by hand (`reset role` first). Of Bruno and Carla, the one with the higher id joined earlier, so that a tie can't pass. People: Ana (organiser), Bruno and Carla (her friends, not each other's), Duarte (Bruno's friend only), Eva (a stranger). Each line is at least one assertion with that name:

```
start: a club with no friends and no book; Ana is its organiser
start: a blank name and one of 61 characters → 22023
invite_friends_only: Bruno, Duarte and Eva asked → 1
invite_blocked: a friend blocked either way → 0
invite_organiser_only: Bruno, joined → P0002
invited_sees_little: my_clubs gives Bruno the name, "Ana", 1 member; club_page → P0002
decline: the invitation goes; asking again → 0; after 30 days (declined_at moved back) → 1
full: 15 people with open invitations; the 16th → P0429, and nobody from that call is invited
twenty_clubs: start and join → P0429
stranger: every function with Eva → P0002, the same as for a club that doesn't exist
closed_tables: select on each of the five tables → 42501
suggest: Bruno → true; Carla, the same book by ISBN-10 → false; one row, by Bruno
same_key: _club_book_key equals the book_key suggest_book stores, for ISBN-10, ISBN-13, hyphens and no ISBN
suggest_current: the book being read → false; an earlier one → true
fifty: the 51st open suggestion → P0429
remove_suggestion: by Bruno (his) and Ana (organiser) works; by Carla → P0002
start_organiser_only: Bruno → P0002
organiser_only: rename, remove, close, finish and set the date, each as joined Bruno → P0002, and nothing changed
start_from_suggestion: it leaves suggestions and is current, with the finish date
start_from_library: a book that is also suggested uses up that suggestion
start_twice: the same suggestion again, and the same library book again → the same id, still one reading, and nobody goes back to unopened
start_second: the first becomes earlier, with ended_at
finish: no current book; the last one is earlier
progress_unopened: before open_club_book → unopened
progress_no_copy, progress_deleted_copy, TO_READ, WISHLIST → not_started
progress_reading: percent 47 → 47; page 100 of 300 → 33; page without a count → reading, null; percent 140 → 100
progress_finished; progress_stopped: percent 40 → stopped, 40
progress_own_copy_only: open_club_book with Ana's copy id, as Bruno → 22023; a deleted copy → 22023
link_kept: open_club_book with null after a copy was linked → the link stays; the linked copy deleted → club_page gives copy null
progress_excluded: hidden to others, the real one to the reader; after show_club_progress(true) shown; the library_prefs row is unchanged
progress_sharing_off: share_activity off → still shown in the club
progress_blocked: Bruno and Carla block each other: hidden both ways, Ana sees both, both still members
suggestion_blocked: Carla sees Bruno's suggestion with by = null
progress_removed: after remove_from_club, Bruno isn't in members and club_page → P0002 for him
rejoin: Bruno showed a private book, leaves, is invited and joins again → unopened; after opening → hidden again
earlier_no_progress: earlier books carry no progress of anyone
unfriended: Ana removes Bruno as a friend → he is still a member
leave_organiser: Ana leaves; Bruno, who joined before Carla, is the organiser; open invitations stay
leave_last: the club and its books are gone
delete_account: delete_my_account() as the organiser gives the same result; her suggestions are gone, the book she suggested and started stays
close: everything of the club is gone, for everyone; as Bruno → P0002
```

- [ ] **Step 2: Write the migration.** What the tests don't settle:
  - Functions that change a club first take `select … from clubs where id = p_club for update`. Joining and starting also take `pg_advisory_xact_lock(hashtext('clubs:' || me::text))`, for the 20-club limit.
  - `start_club_book` returns the current book's id when the asked book has its `book_key`, or when the suggestion is the row being read.
  - `suggest_club_book` ends with `on conflict do nothing` on the partial index.
  - One `after delete` row trigger on `club_members` (only when the deleted row was `joined`) serves leaving, being removed and deleting an account. It deletes the person's `club_readers` rows for the club, so that coming back starts from nothing; then the organiser's place passes on: lock the club; if nobody joined is left, delete the club; else, if the deleted row was the organiser, the lowest `(joined_at, person)` becomes it. When the club itself is being deleted there is nothing left to do.
  - `_club_progress` compares `library_prefs.id` with `'share_excluded.' || copy_id` as text: a library id is text, and a cast could fail. Percentage: `pct` is `coalesce(progress_percent, round(current_page * 100.0 / nullif(greatest(page_count, 0), 0)))`, then `case when pct is not null then least(100, greatest(0, pct)) end`. Without the `case`, `greatest(0, null)` is 0 and an unknown percentage would read "0%".
  - `_club_progress` gives the reader's real state. `club_page` turns it into `hidden` for others when the copy is excluded and not shown, or when the two are blocked.
  - `my_clubs` leaves out invitations from someone blocked; accepting one → `P0002`.
  - Members are ordered by `joined_at`, then open invitations (only the organiser gets those rows); suggestions newest first; earlier books by `ended_at`, newest first.
- [ ] **Step 3: Read it once against `supabase-postgres-best-practices`** (indexes on foreign keys, `search_path`, locks) and check that every function is in the final `revoke` and `grant` lists.
- [ ] **Step 4: Commit** `Add book clubs to the database`. The tests run on GitHub after the push (Task 10).

### Task 2: Database: notes and news

**Files:** Modify `supabase/migrations/2026122603_book_clubs.sql`; Test `supabase/tests/book_club_notes_test.sql`

**Interfaces:**
- Consumes: Task 1's tables, `_club_progress`, `_require_member`.
- Produces (called by the apps only in part 2):
  - `club_notes_of(p_book bigint) returns jsonb`: `{point, percent_known, show_all, notes: [{id, writer, point, body, created_at, edited, replies: [{id, writer, body, created_at, edited}]}], ahead: [point]}`
  - `add_club_note(p_book bigint, p_point int, p_body text) returns bigint`, `reply_to_club_note(p_note bigint, p_body text) returns bigint`
  - `edit_club_note(p_note bigint, p_body text, p_point int default null)`, `delete_club_note(p_note bigint)`, `show_all_club_notes(p_book bigint)`, `mark_club_notes_seen(p_book bigint)`: `returns void`
  - `club_news(p_since timestamptz) returns table (kind text, club bigint, club_name text, person_name text, title text, notes int, at timestamptz)`, kinds `invited | started | notes`
  - Internal: `_club_point(p_book bigint, p_person uuid) returns int`: how far they really are: finished 100; reading or stopped its percentage, unknown 0; anything else 0. An excluded copy counts with its real progress. This is the limit for adding and moving notes.
  - Reading notes uses the same point, except that `show_all_notes` opens every note while the copy is `DID_NOT_FINISH`, and only then.

- [ ] **Step 1: Write the failing tests** (times set by hand, as in Task 1):

```
hidden: Bruno at 47%, Ana's note at 55% → not in notes; ahead = [55]; the returned text contains neither its body nor Ana's id
at_point: at 55% he sees it; back to 50% → hidden again
own: a writer sees their own note, also after going back
finished_sees_all; stopped keeps 40; show_all_club_notes opens every note
show_all_limits: stopped at 40 with show-all, a note at 41 → 22023; back to READING at 40 → the note at 55 hides again
not_ahead: Bruno at 47% adding or moving a note to 48 → 22023
lengths: 0 and 1001 characters → 22023
reply_hidden_note: replying to a note he can't see → P0002; a reply to a reply → 22023
replies_with_note: replies come only with their note, oldest first; notes by point, then by date
unknown_percent: page without a count → point 0, percent_known false
outsiders: invited, stranger, removed member → P0002 on every note function
blocked: notes and replies hidden both ways, and not counted in ahead
edit_delete: the writer edits (edited = true) and deletes; the organiser deletes any, edits none; deleting a note takes its replies
hundred: the 101st note or reply in a day → P0429
earlier_book: reading and writing still work after the club moved on
leave_keep and leave_delete: notes stay; with p_delete_notes they go
news_invited, news_started: once, after p_since; started not to the organiser who started it; none from someone blocked
news_notes: 3 readable notes by others since the last visit → one row, notes = 3; a hidden note is never counted; a note passed by reading on is; none after mark_club_notes_seen
```

- [ ] **Step 2: Reports keep a club note's text.** `alter table reports add column club_note bigint references club_notes (id) on delete set null, add column reported_note text`, with `insert (club_note)` granted. `set_reported_username()` is replaced by itself plus one step: when `club_note` is set, `reported_note` is that note's text, only if its writer is the reported person. The apps cut a report's details at 1000 characters, so a long note sent that way would lose its end. Test `report`: the full 1000 characters are kept, also after the note is deleted; another person's note leaves it null; a report without a note works as today.
- [ ] **Step 3: Write the functions.** A note counts as news when the reader can read it, didn't write it, and `created_at > seen_at or point > seen_point`. `mark_club_notes_seen` stores now and `_club_point`. Before the first visit `seen_at` counts as the day the member joined. A reply uses its note's point.
- [ ] **Step 4: Commit** `Add club notes to the database`.

### Task 3: Website: model, texts, server calls

**Files:** Create `web/src/clubs/model.ts`, `text.ts`, `api.ts`; Test `text.test.ts`, `api.test.ts`. Modify `web/src/community/api.ts` (export `run`, `wellFormed` and a `personFrom(client)` builder; no change in behaviour).

**Interfaces:**
- Consumes: Task 1's functions; `Person`, `FeedBook`, `CommunityError`, `coverLink`.
- Produces:

```ts
type ClubProgress = { kind: 'unopened' | 'hidden' | 'not_started' | 'reading' | 'finished' | 'stopped'; percent: number | null }
type ClubSummary = { id: number; name: string; members: number; title: string | null; mine: ClubProgress | null }
type ClubInvitation = { id: number; name: string; members: number; inviter: string | null }
type ClubMember = { person: Person; joined: boolean; organiser: boolean; progress: ClubProgress | null }
type CurrentBook = { id: number; book: FeedBook; finishBy: string | null; opened: boolean; copy: string | null; excluded: boolean; shown: boolean; mine: ClubProgress }
type Club = { id: number; name: string; organiser: boolean; members: ClubMember[]; current: CurrentBook | null
  suggestions: { id: number; book: FeedBook; by: Person | null }[]; earlier: { id: number; book: FeedBook }[] }
createClubsApi(client: SupabaseClient): ClubsApi   // mine, page, start, invite, answer, rename, remove, leave, close,
                                                   // suggest, removeSuggestion, startBook, finishBook, setFinish, openBook, showProgress
progressText(p: ClubProgress): string
finishText(date: string, today: Date): string
invitedText(sent: number, asked: number): string
clubMessage(e: unknown, doing: 'open' | 'join' | 'start' | 'invite' | 'suggest' | 'link'): string
```

`startBook(club, { suggestion } | { book }, finish: string | null)`. A club's `FeedBook` has `shareId: ''` and `currentPage: null`.

- [ ] **Step 1: Write the failing tests:**

```ts
expect(progressText({ kind: 'reading', percent: 47 })).toBe('47%')        // and one line per text in the table
expect(finishText('2027-01-31', new Date(2027, 0, 1))).toBe('Finish by 31 January')
expect(finishText('2027-01-31', new Date(2026, 11, 26))).toBe('Finish by 31 January 2027')
// run with TZ=America/Los_Angeles and Pacific/Auckland: still 31 January
expect(clubMessage(new CommunityError('too_many', ''), 'invite')).toBe('A club has at most 15 people, open invitations included.')
expect(clubMessage(new CommunityError('not_available', ''), 'open')).toBe("This club isn't available.")
expect(clubMessage(new CommunityError('rejected', ''), 'link')).toBe("Your library isn't saved online yet. Try again in a moment.")
// api: page() reads the JSON of Task 1; an unknown progress kind reads as hidden; suggest() sends no private cover photo
```

- [ ] **Step 2:** `npx vitest run src/clubs` → FAIL, modules not found.
- [ ] **Step 3: Implement.** Dates are split by hand, never `new Date('2027-01-31')`, which is UTC. Offline and unknown errors use `communityMessage`.
- [ ] **Step 4:** `npx vitest run src/clubs src/community` → PASS.
- [ ] **Step 5: Commit** `Add the website's club calls`.

### Task 4: Website: opening a club

**Files:** Create `web/src/clubs/openClub.ts`; Test `openClub.test.ts`

**Interfaces:**
- Consumes: `ClubsApi`; `LibraryStore.refresh()`, `.books()`; `findInLibrary` from `web/src/text/keys.ts`; `addBook`, `foundFrom`.
- Produces: `openClub(api: ClubsApi, store: LibraryStore, id: number): Promise<Club>`, `linkCopy(api, store, book: CurrentBook, copy: string): Promise<void>`, `addForClub(api, store, book: CurrentBook): Promise<void>`

- [ ] **Step 1: Write the failing tests** (fake timers, a fake api and store):

```
saves first: refresh() ends before page() is called
slow save: refresh() never ends → page() is called after 5000 ms
failed save: refresh() rejects → page() is still called
first opening: opened false, a matching book → openBook(id, copyId), then page() again; the second page is returned
no match, first opening: openBook(id, null), copy stays null
no match, opened before: openBook isn't called
already opened, copy linked: openBook isn't called, page() runs once
copy null but opened, and a matching book is there now → openBook(id, copyId), then page() again
a copy the server knows but this device doesn't have yet → openBook isn't called: the link is never replaced from here
no current book → page() once
found copy not on the server yet (openBook → rejected) → openBook(id, null); the page still opens
addForClub: adds as To read, waits for refresh(), then openBook with the new id; rejected → the error reaches the caller
```

- [ ] **Step 2:** run → FAIL. **Step 3:** implement. **Step 4:** run → PASS.
- [ ] **Step 5: Commit** `Open a club with the reader's own copy`.

### Task 5: Website: section, club page, dialogs

**Files:** Create `ClubsSection.tsx`, `StartClub.tsx`, `ClubPage.tsx`, `ClubDialogs.tsx`, `BookPicker.tsx`, `clubs.test.tsx`, `web/src/community/FriendPicker.tsx`. Modify `SuggestDialog.tsx`, `CommunityPage.tsx` (above `<SuggestedToYou />`, Friends tab only), `useCommunity.ts` and `App.tsx` (`openClub(id: number)`, route `/community/club/$id`), `web/src/shell/pageTitle.ts`, `web/src/theme.css`, `web/src/community/useLoaded.ts` (an optional third argument `message: (e: unknown) => string = communityMessage`, and `kind: CommunityErrorKind | null` in the result; today's callers don't change), and the local `web/src/preview.tsx`.

**Interfaces:**
- Consumes: Tasks 3 and 4; `useLoaded`, `Dialog`, `LoadError`, `Avatar`, `CommunityCover`, `NeedsProfile`, `useToast`, `suggestedBook`, `defaultLookup.searchTitle`.
- Produces: `<FriendPicker friends chosen onToggle max />`; `<BookPicker store lookup onPick={(book: FeedBook) => void} />` (own books as you type, then "Search for other books" on request); `<ClubsSection />`; `<ClubPage id />`.

- [ ] **Step 1: Write the failing tests** (Testing Library, texts from the table):

```
section: nothing yet; clubs and an invitation; Join, then the club is a row; No thanks, then it's gone
section: only on the Friends tab; a failed load says so and leaves the feed working
start: Start is off until there's a name; works with no friend chosen; opens the new club
page, no book: the organiser sees Start reading beside a suggestion, Bruno doesn't
page, reading: every progress text; "You" for the reader; bars only where there is a percentage
page: no copy → both buttons; private book → Show my progress, then Hide my progress
suggest: a library book, then a search result; one already there → "It's already on the list"
start reading: with a date; with a current book it asks first; Cancel changes nothing
start reading: from the organiser's library, without a suggestion
finish: asks, then "No book being read now"
finish date: the organiser changes it, and clears it (the line goes); Bruno sees no button
suggestions: "suggested by Rui", "suggested by you"; Remove on one's own and, for the organiser, on all
another copy: Use another copy → choose from the library → openBook with that copy
members: the organiser invites, takes back, removes, renames; Bruno gets only Leave
leave: the three texts; close: asks
removed meanwhile: an action fails, the page loads again, and only when that says not available: "This club isn't available." and a way back to Community
a suggestion removed, or a reading finished, by someone else meanwhile: the action fails, the page loads again and shows the club as it is now, with "The club changed. Here is how it is now."
offline: the message and Try again
SuggestDialog's existing tests still pass
```

- [ ] **Step 2:** `npx vitest run src/clubs` → FAIL. **Step 3:** implement; progress bars carry `role="progressbar"` with the member's name; the organiser's actions (Invite, Rename, Close club) sit under Members.
- [ ] **Step 4:** `npx vitest run src/clubs src/community`, `npx tsc -b`, `npx eslint .` → no failure, no output.
- [ ] **Step 5: Pictures** at 360 px and 1280 px in all eight themes, through the preview page: section with an invitation; page with no book; page while reading with 15 members, a 60-character name and a 300-character title. Nothing cut or overlapping.
- [ ] **Step 6: Commit** `Add book clubs to the website`.

### Task 6: Android: model, texts, server calls

**Files:** Create `social/model/Clubs.kt`, `social/ClubsService.kt`, `social/ClubText.kt`, `social/supabase/ClubRows.kt`, `SupabaseClubs.kt`. Modify `social/Services.kt` (`SocialServices` gets `val clubs: ClubsService? = null`, last), `SupabaseSocial.kt` (creates it with its client, `call` and `avatarUrl`). Test `shared/src/commonTest/…/social/ClubTextTest.kt`, `ClubRowsTest.kt`.

**Interfaces:**
- Consumes: Task 1's functions and JSON.
- Produces: the types of Task 3 as data classes with the same field names (`enum class ProgressKind { UNOPENED, HIDDEN, NOT_STARTED, READING, FINISHED, STOPPED }`, `finishBy: LocalDate?`, ids `Long`); `MyClubs(clubs, invitations)`; `interface ClubsService` with suspend functions named as `ClubsApi`'s; `progressText(ClubProgress)`, `finishText(LocalDate, today: LocalDate)`, `invitedText(sent, asked)`, `clubMessage(Throwable, ClubAction)`.

- [ ] **Step 1: Write the failing tests:** the cases of Task 3, with the same JSON text and the same expected texts; an unknown kind reads as `HIDDEN`; a field added to the JSON later is ignored.
- [ ] **Step 2: Implement.** `ClubsService` follows `ActivityService`: it throws only `SocialException`.
- [ ] **Step 3: Commit** `Add Android's club calls`. It is compiled and run with Task 7: one Gradle run for both.

### Task 7: Android: view models

**Files:** Create `ui/social/clubs/ClubsViewModel.kt`, `ClubViewModel.kt`. Modify `AppContainer.kt` and `library/LibrarySpace.kt` (`suspend fun bookUuid(id: Long): String?`, `suspend fun bookIdOf(uuid: String): Long?`, from the lambdas `LibrarySpace` already has). Test `shared/src/commonTest/…/ui/social/clubs/ClubViewModelTest.kt`, `ClubsViewModelTest.kt`.

**Interfaces:**
- Consumes: `ClubsService`; `AppContainer.syncNow()`; `sameTitleInLibrary`/`findInLibrary`; `Book.toSuggestedBook()`; `PublicBookSearch.search`; `BookRepository.save` (`SaveResult.Saved.id`).
- Produces: `ClubLibrary` (an interface over the container: `suspend sync()`, `suspend books(): List<Book>`, `suspend uuidOf(Long)`, `suspend idOf(String)`, `suspend add(FeedBook): Long?`: the id of the copy already there, or of the one saved as To read, or null when it can't be saved: "Couldn't add the book. Try again."); `ClubsViewModel(clubs, friends)`; `ClubViewModel(clubs, friends, library, search, id)` with `state: StateFlow<ClubState>` (`club`, `loading`, `error`, `gone`, `busy`, `message`) and one function per action.

- [ ] **Step 1: Write the failing tests:** every case of Task 4 with the same names, plus: the phone's own library is open instead of the account's (`uuidOf` gives an id the server doesn't know → the page still opens); a second tap while `busy` does nothing; `NOT_AVAILABLE` from an action loads the page again with the message "The club changed…", and only `NOT_AVAILABLE` from the page itself sets `gone`.
- [ ] **Step 2: Implement.** Coming back to the screen (from adding a book, or from the background) loads it again.
- [ ] **Step 3: Run** `:shared:testAndroidHostTest --tests "*Club*"` to a log → PASS. To see them fail first, run once with the view models' bodies as `TODO()`.
- [ ] **Step 4: Commit** `Add Android's club state`.

### Task 8: Android: section, club screen, sheets

**Files:** Create `ClubsSection.kt`, `StartClubSheet.kt`, `ClubScreen.kt`, `ClubSheets.kt`, `BookPicker.kt`, `ui/social/FriendPicker.kt`. Modify `BookSuggestions.kt`, `ActivityScreen.kt` (the header holds the clubs section on Friends, then the suggestions; it also shows when the feed is empty or failed), `MyBooksNavHost.kt` (`const val CLUB = "club/{id}"`, `fun club(id: Long)`). Test `androidApp/src/test/…/ClubsUiTest.kt`, `ClubsShotTest.kt` (as `FeedBrainshelfShotTest`, pictures in `build/screenshots/clubs`).

**Interfaces:**
- Consumes: Tasks 6 and 7; `PersonAvatar`, `BookCover` (`ui/components`), the Material `DatePicker` as `ui/detail/ReadingSection.kt` uses it (its dates are UTC midnights: convert to `LocalDate` in UTC).
- Produces: `ClubsSection(state, onStart, onOpen, onAnswer)`, `ClubScreen(viewModel, onBack, onOpenPerson)`, `FriendPicker(friends, chosen, onToggle, max)`.

- [ ] **Step 1: Write the failing UI tests:** the cases of Task 5, with the same texts. `BookSuggestionsUiTest` still passes unchanged.
- [ ] **Step 2: Implement**, with the website's order of sections and the same button names. Lists use `key` and `contentType`. Bars have a content description: "Ana, 68%".
- [ ] **Step 3: Run** `:androidApp:testDebugUnitTest --tests "*Clubs*" --tests "*BookSuggestions*"` → PASS, with the pictures of Task 5 in every look, and one at font scale 2.0. Compare each with the website's.
- [ ] **Step 4: Commit** `Add book clubs to Android`.

### Task 9: Public pages

**Files:** Modify `docs/privacy.html`, `docs/delete-account.html`, `docs/community-rules.html`, `README.md`, `store-listing/paste/en-whats-new.txt`, `pt-whats-new.txt`

- [ ] **Step 1: Privacy page.** In the community list: a club's name, members, invitations, suggested and read books; "Members of a club see your name, photo and username, and your progress on the book the club is reading, even if you don't share your activity. A book marked \"Don't share\" stays hidden until you choose to show it in the club." Leaving stops it at once. In "Deleting your data": club memberships and suggestions go too, and the same in the list of `delete-account.html`. New date.
- [ ] **Step 2: Community rules**, English and Portuguese: they also cover club names. New date. Notes, replies and how to report them are added with part 2, when they exist.
- [ ] **Step 3: README** one entry under Community; release notes one line: "Book clubs: read a book together with friends and see how far each one is." In Portuguese: "Clubes de leitura: leia um livro com amigos e veja em que ponto vai cada um."
- [ ] **Step 4:** `python scripts/check-public-pages.py` → no error. **Commit** `Describe book clubs on the public pages`.

### Task 10: The whole check

- [ ] **Step 1:** Website: `npx vitest run --maxWorkers=3 --minWorkers=1`, `npx tsc -b`, `npx eslint .` → no failure.
- [ ] **Step 2:** Then Android: `:shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidReader:testDebugUnitTest` → no failure.
- [ ] **Step 3:** An independent reviewer, a separate agent on the most capable model, reads the whole branch with this plan, the design and the Review Focus list. The migration gets special care: who can read what. Its findings are fixed, each with a test.
- [ ] **Step 4:** The owner sees the pictures, Android and website side by side, and says whether to push.
- [ ] **Step 5:** After the push, GitHub runs the database tests for the first time. They must be green **before** the owner applies the migration. The order is: green, the owner applies the migration, merge.
- [ ] **Step 6:** By hand with two accounts, after the merge: start a club without a book, invite, join, suggest, start with a date, move the progress, mark the book "Don't share", leave. Only clubs made for this are deleted afterwards.
