# Shared covers Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A book shared in the community shows the cover its owner sees, also when that cover came late, and no public copy of a photo outlives its use.

**Architecture:** The server already has every signed-in reader's library, so it keeps the cover links of shared books right by itself; that also helps apps already installed. Photos need the app: both apps retry a public copy that failed, notice a replaced photo, and ask the server which shared books still lack theirs. Covers the community can't show (a friend's photo, a link from another website) become the book's own photo, through the "keep covers" step both apps already have.

**Tech Stack:** Postgres (Supabase migration, pgTAP), TypeScript/React (`web/`), Kotlin Multiplatform (`shared/`).

**Spec:** the covers audit of 2026-12-31 (kept outside the repository), its errors 1, 2, 3, 4, 6 and 7.

## Global Constraints

- One migration, `supabase/migrations/2026123101_shared_covers_kept.sql`. The owner applies it **before** the merge. The new apps must also work without it (a missing function is ignored).
- "Don't share this book" always wins: no copy, no repair, no offer.
- Repairing or replacing a cover never adds a feed entry and never puts a book in the community that isn't there.
- `allowed_cover_url` is not widened: the server keeps accepting only the four cover sites and its own copies.
- At most 20 books repaired per start, as with "keep covers".
- No new screens and no changed layout.
- pgTAP tests also run on PGlite: no `results_eq`.

## Review Focus

- **Offline while sharing a photo:** friends keep seeing the old cover, and the new one goes out when the connection returns, without another edit.
- **A photo replaced because it showed too much:** the old picture must not stay public because the upload of the new one failed.
- **Sharing turned off while a club shows the cover:** the club keeps it, everything else goes.
- **Two devices at once:** the clean-up on one never removes a copy the other has just uploaded and not yet published.
- **A pasted link whose website refuses the download:** the reader keeps the cover, and nothing loops or slows the app.

---

### Task 1: The server keeps covers right

**Files:**
- Create: `supabase/migrations/2026123101_shared_covers_kept.sql`
- Test: `supabase/tests/shared_covers_kept_test.sql`

**Interfaces, produced:**
- Trigger `library_books_shared_cover` after update of `cover_url` on `library_books`, when the value differs.
- `publish_book(book jsonb, before jsonb)`: same signature.
- `my_shared_books_missing_photo() returns setof uuid`: mine, not excluded, whose library cover is `'photo'` and whose shared cover is not one of my own copies; random order, at most 20.
- `my_unused_shared_covers() returns setof text`: object names (`<owner>/<id>.jpg`) in my `shared-covers` folder that nothing uses.

- [ ] **Step 1: Write the failing tests** (names are the pgTAP descriptions)
  - `a_link_found_later_reaches_the_shared_book`: shared book without cover, library cover becomes `https://covers.openlibrary.org/b/id/1-M.jpg` through `sync_push`: the shared cover is that link, `updated_at` is unchanged and `activities` has no new row.
  - `a_removed_cover_leaves_the_shared_book` and `a_link_the_community_refuses_leaves_no_cover`: the shared cover is null.
  - `a_photo_leaves_the_shared_cover_until_its_copy_comes`: library cover becomes `'photo'`, shared cover unchanged.
  - `a_publish_without_its_photo_keeps_the_cover_there_was`: library `'photo'`, `publish_book` with `cover_url` null: unchanged. With library cover null: null.
  - `links_missing_until_now_are_repaired`: the migration's one-time update, run again inside the test on a row set to null.
  - `books_missing_their_photo_are_listed`: lists null and other sites' links, not own copies, excluded books, deleted books or other people's.
  - `unused_copies_are_listed`: sharing on: not one used by a shared book, a club or a year card, nor one younger than a day. Sharing off: all except those a club uses.
  - `someone_elses_copies_are_never_listed`, and both functions refuse `anon`.
- [ ] **Step 2:** `bash /tmp/dbt.sh shared_covers_kept_test.sql`. Expected: fails on the missing functions.
- [ ] **Step 3: Write the migration.**
  - Trigger: link accepted by `allowed_cover_url` → that link; `'photo'` → nothing; anything else → null. A library id that is no uuid is ignored, as `_unshare_excluded_book` does. Take no lock beyond the row.
  - `publish_book`: the body of `2026122901`, with one addition: when `v_cover` is null and the owner's library cover for this book is `'photo'`, keep `stored.cover_url`.
  - One-time update: shared books without cover whose library cover is an accepted link get it.
  - Both functions `security definer`, `set search_path = public, pg_temp`, execute for `authenticated` only.
- [ ] **Step 4:** Run every file in `supabase/tests` through `/tmp/dbt.sh`. Expected: all pass.
- [ ] **Step 5: Commit** "Keep the covers of shared books right on the server".

### Task 2: The website sends late, failed and replaced photos

**Files:**
- Modify: `web/src/sync/store.ts`, `web/src/sync/queue.ts`, `web/src/share/publisher.ts`, `web/src/share/photoCopies.ts`, `web/src/App.tsx`
- Test: `web/src/share/publisher.test.ts`, `web/src/share/photoCopies.test.ts`, `web/src/sync/store.test.ts`

**Interfaces, produced:**
- `LocalChangeWithOrigin` gets a last argument `fields: string[]`, the names of the fields stamped by the change.
- `PendingPublish` (`kind: 'publish'`) gets `cover?: boolean`: sent although nothing else differs, but only for a book the server already has.
- `Publisher.repairPhotoCovers(): Promise<void>` replaces `sharePhotoCovers()`; `SHARED_PHOTO_COVERS` goes.
- `class PhotoMissing extends Error` in `photoCopies.ts`: the private photo isn't on the server, so trying again is pointless.

- [ ] **Step 1: Write the failing tests**
  - `aReplacedPhotoIsSentAgain`: a restamped `cover_url: 'photo'` publishes a shared book once; `aReplacedPhotoDoesNotShareABookThatIsNotShared`.
  - `aFailedCopyIsTriedAgainUntilItWorks`: the first copy fails, the book is published, and after the retry delay it is published again with the path. The waits grow 5 s, 15 s, 60 s, 300 s, although each publish itself succeeds.
  - `aMissingPhotoIsNotTriedAgain` (`PhotoMissing`).
  - `aBookEditedWhileItsCopyWaitsGoesOutAtOnce`.
  - `booksWithoutTheirPhotoAreRepairedAtStart`: ids from `my_shared_books_missing_photo` are published; an excluded one isn't; a refused or missing function does nothing.
  - `theOldCopyStaysWhenTheNewOneCannotBeMade`: `copy` is tried first and `remove` is called only after an "already exists" answer.
  - Change `whenTheCopyFailsTheBookIsStillPublishedWithoutACover` and `booksSharedBeforeGetTheirPhotoCoversOnce` to the new behaviour.
- [ ] **Step 2:** Run the three files. Expected: the new tests fail.
- [ ] **Step 3: Implement.** A failed copy does not reset `failures`; the entry stays in `pending` with `cover: true` and the drain moves on to the other books.
- [ ] **Step 4:** Run `web/src/share`, `web/src/sync`, `tsc`, `eslint`. Expected: pass.
- [ ] **Step 5: Commit** "Website: send a shared book's photo when it comes late, failed or was replaced".

### Task 3: Android sends late and failed photos

**Files:**
- Modify: `shared/.../share/Publisher.kt`, `share/SharedCovers.kt`, `social/supabase/SupabaseSocial.kt`, `AppContainer.kt`
- Test: `share/SharedCoversTest.kt`, `share/PublisherTest.kt`, `social/supabase/SupabaseSocialTest.kt`

**Interfaces, produced:**
- `SharedCovers.missing(): List<String>` (uuids from `my_shared_books_missing_photo`; empty when the function isn't there).
- `Publisher` parameter `bookIdOf: suspend (String) -> Long?`; `prefs` and `SHARED_PHOTO_COVERS` go.

- [ ] **Step 1: Write the failing tests**
  - `aFailedPhotoUploadKeepsTheBookWaiting`: published without cover, row still `pending`; the next `syncNow` sends it with the path, and the row is done.
  - `aPhotoThatIsNotOnThisPhoneIsNotTriedAgain`: `coverStore.read` returns null, row done.
  - `booksWithoutTheirPhotoAreRepairedOncePerStart`: also for a book this phone has no share row for; not for an excluded or deleted one; a second `syncNow` doesn't ask again.
  - `aServerWithoutTheRepairListIsFine`.
  - Change `whenTheUploadFailsTheBookIsPublishedWithoutACover` and `booksSharedBeforeAreSentAgainOnceWithTheirPhoto`.
- [ ] **Step 2:** `bash /tmp/gr.sh LOG :shared:testAndroidHostTest --tests '*share*' --tests '*SupabaseSocialTest*'`. Expected: the new tests fail.
- [ ] **Step 3: Implement.** `sharedPhoto` tells "none here" from "upload failed"; only the second keeps the row waiting.
- [ ] **Step 4:** Same command. Expected: pass.
- [ ] **Step 5: Commit** "Android: send a shared book's photo again when its upload failed".

### Task 4: No public copy outlives its use

**Files:**
- Modify: `web/src/community/api.ts`, `web/src/community/AccountPage.tsx`, `web/src/App.tsx`, `shared/.../social/supabase/SupabaseSocial.kt`, `share/SharedCovers.kt`, `share/SharingStatus.kt`, `AppContainer.kt`, `docs/privacy.html`, `docs/delete-account.html`
- Test: `web/src/community/community.test.tsx` or the file that tests `deleteAccount`, `SupabaseSocialTest.kt`, `SharingStatusTest.kt`

**Interfaces, produced:** `removeUnusedCopies()` in the website's community API and `SharedCovers.removeUnused()` on Android: asks `my_unused_shared_covers`, removes the files 100 at a time, and never throws.

- [ ] **Step 1: Write the failing tests**
  - `deletingTheAccountRemovesThePublicCopiesToo`: both folders are listed and emptied before `delete_my_account`; when that fails, the account isn't deleted (as today for `covers`).
  - `turningSharingOffRemovesThePublicCopies`: after `set_share_activity(false)` the listed files are removed; a failure doesn't undo the switch.
  - `copiesLeftBehindAreRemovedAtTheNextStart`, with sharing on or off.
- [ ] **Step 2:** Run them. Expected: fail.
- [ ] **Step 3: Implement**, with one helper for both folders on each side.
- [ ] **Step 4: Correct the public texts.**
  - `privacy.html`, shared books: "If a shared book's cover is your own photo, a copy of that photo is stored for the community, and anyone with its link can open it. The copy is removed when you stop sharing the book, turn off sharing or delete your account. If one of your clubs shows that book, the club keeps its copy until the book leaves the club, you leave it or you delete your account."
  - `privacy.html`, book details and covers: covers from the National Library, from other websites and from links you paste are fetched through the picture service wsrv.nl, which gets the picture's address and nothing about your library.
  - Deletion lists of both pages: add "the public copies of your cover photos".
- [ ] **Step 5:** Run the tests and `PYTHONUTF8=1 python scripts/check-public-pages.py`. Expected: pass and `PUBLIC PAGES OK`.
- [ ] **Step 6: Commit** "Remove the public copies of cover photos with the account and with sharing".

### Task 5: Covers the community can't show become own photos

**Files:**
- Modify: `web/src/covers/keepCovers.ts`, `shared/.../data/covers/CoverKeeper.kt`, `shared/.../data/BookRepository.kt`
- Test: `web/src/covers/keepCovers.test.ts`, `CoverKeeperTest.kt`, `KeepCoversTest` cases beside the existing ones

**Interfaces:** `isUnreliableCover(url)` and `keeperDownloadUrl(url)` keep their signatures on both sides.

- [ ] **Step 1: Write the failing tests**, the same cases on both sides
  - Unreliable: a copy of another reader in `shared-covers`, any other website over `https` or `http`. Reliable: Google Books (both addresses), Open Library, `photo`, `cover:…`, null.
  - Download: a reader's copy and New books covers directly, everything else through `wsrv.nl` as a JPEG 1000 wide; the National Library still over `http`, other sites with their own address.
  - `aPastedLinkBecomesAPhotoAtOnce`: also when the link is put on a book that was already there, and after another link of the same book had failed.
  - `aLinkThatCannotBeFetchedStays`: the book keeps it, and it is tried once per link per start.
- [ ] **Step 2:** Run them. Expected: fail.
- [ ] **Step 3: Implement.** "Tried" remembers book and link. On Android the update path of `save` starts the keeper as the insert path does.
- [ ] **Step 4:** Run them. Expected: pass.
- [ ] **Step 5: Commit** "Keep a friend's cover and a pasted link as the book's own photo".

### Task 6: Whole check

- [ ] Whole Android suite, whole website suite, every pgTAP file, `check-public-pages.py`, website build, README lines about covers.
- [ ] Independent review of the branch.
- [ ] Hand the owner: the migration to apply, and one read-only query listing `shared-covers` folders whose account no longer exists, to empty by hand in the Supabase dashboard. Someone deleted by email also needs their `covers` and `shared-covers` folders emptied there.

## Left out

- Photo covers in "Suggest to a friend" (error 5): leaving them out was an earlier decision.
- New file names for replaced photos (error 8): a phone may show the old picture from its own memory for a while. Clubs and year cards point at the present names, so this needs its own design.
- Covers of clubs after the owner deletes the book (error 10), covers of free classics and EPUB files (error 13), and wider offers between readers (needs a mockup).
