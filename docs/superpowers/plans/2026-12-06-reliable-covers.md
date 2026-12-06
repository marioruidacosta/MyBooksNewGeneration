# Reliable covers Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** BN covers are fetched once and served reliably: from GitHub Pages for New books, as the book's own photo in the library.

**Architecture:** The releases job gains a cover step that downloads BN images (http), scales them and publishes them next to the month files. Both apps show that address for New books, and a small "cover keeper" turns unreliable cover links in the library into own photos, which then sync as photos already do.

**Tech Stack:** Kotlin/JVM job (`releases/`, JDK `HttpClient` + `ImageIO`), KMP shared (Ktor, `CoverStore`), React web (`uploadCover`, `LibraryStore`).

**Spec:** `docs/superpowers/specs/2026-12-06-reliable-covers-design.md`

## Global Constraints

- Apps stay https-only: no cleartext exception, no http image URLs in the web.
- Only the job fetches BN over http. Apps fetch BN through `https://wsrv.nl/?url=<encoded http BN address>&w=1000&output=jpg`.
- Published cover address: `https://marioruidacosta.github.io/MyBooks/releases/covers/<book id>.jpg`, 480 px wide JPEG.
- "Unreliable cover link" = host `rnod.bnportugal.gov.pt`, or prefix `https://marioruidacosta.github.io/MyBooks/releases/covers/`.
- Own photos and Google Books / Open Library links are never touched.
- No new dependencies. No paid services.

## Review Focus

1. Month files written before this change have `cover` = a BN address and no `bnCover`: the job must treat that as the BN source (else nothing gets covers until a rebuild).
2. A rebuild deletes `data/releases` (covers included): one run must fetch all ~550 covers, so the per-run limit is 1000, 1 s apart (spec said 100 at 2 s — ruling: the rebuild would otherwise leave most books coverless for a week).
3. BN answers 200 with an HTML error page: must be rejected (ImageIO returns null), not saved as a cover.
4. The keeper runs while the user edits the same book: it must save only `coverUrl`, re-reading the book first.
5. Two passes at once (start + an add): a single-flight guard, so one book is not downloaded twice.

---

### Task 1: Job — download, scale and publish covers

**Files:**
- Modify: `releases/src/main/kotlin/com/mcosta/mybooks/releases/Model.kt` (add `bnCover: String? = null` to `ReleaseBook`)
- Modify: `releases/src/main/kotlin/com/mcosta/mybooks/releases/BookExtractor.kt:44` (BN address goes to `bnCover`; `cover` stays null)
- Modify: `releases/src/main/kotlin/com/mcosta/mybooks/releases/DataStore.kt` (covers dir helpers, `putMonth`)
- Create: `releases/src/main/kotlin/com/mcosta/mybooks/releases/CoverStep.kt`
- Modify: `releases/src/main/kotlin/com/mcosta/mybooks/releases/Main.kt` (run `CoverStep` after `ReleasesJob`)
- Test: `releases/src/test/kotlin/com/mcosta/mybooks/releases/CoverStepTest.kt`, `BookExtractorTest.kt`

**Interfaces:**
- Produces: `class CoverStep(store: DataStore, download: (String) -> ByteArray?, siteUrl: String = SITE_URL, limit: Int = 1000, pause: () -> Unit = { Thread.sleep(1000) })` with `fun run(): CoverSummary(fetched: Int, failed: Int, deleted: Int)`.
- Produces: `const val SITE_URL = "https://marioruidacosta.github.io/MyBooks/releases"`; `fun scaledJpeg(bytes: ByteArray, width: Int = 480): ByteArray?` (null when not an image).
- `DataStore`: `fun coverPath(id: String): Path` (`releases/covers/<id>.jpg`), `fun coverIds(): Set<String>`, `fun putMonth(file: MonthFile)`.

Behaviour of `run()`, over every kept month file (`store.months()`):
- source = `bnCover ?: cover?.takeIf { "/ImagesBN/" in it }` (Review Focus 1).
- file exists → `cover = "$SITE_URL/covers/<id>.jpg"`, `bnCover = source`.
- no file, source set, under limit → download (try the address as http first, then as given), `scaledJpeg`, write file, set `cover`; failure → `cover = null`, `bnCover = source`, counted in `failed`.
- delete cover files whose id is in no kept month.
- rewrite only month files that changed (`putMonth`).
- `Main`: real `download` uses `java.net.http.HttpClient` (redirect NORMAL, 20 s timeout), returns body on 200, else null; the step's failure never fails the run (a failed harvest still exits non-zero as today).

- [ ] **Step 1: Write the failing tests** (`CoverStepTest`, fake `download`, temp dir, `pause = {}`)
  - `downloadsScalesAndPublishes`: a 1000×1500 PNG source → file exists, `ImageIO.read(file).width == 480`, month JSON `cover == "$SITE_URL/covers/7.jpg"`, `bnCover` == source.
  - `oldFilesWithABnCoverAreMigrated`: month written with `cover = "https://rnod.bnportugal.gov.pt/ImagesBN/x"`, no `bnCover` → downloaded and `bnCover` == that address.
  - `aFailedDownloadIsRetriedNextRun`: download returns null → `cover == null`, `bnCover` kept, `failed == 1`; second run with a working download → cover set.
  - `notAnImageIsRejected`: download returns `"<html>".toByteArray()` → no file, `cover == null`.
  - `limitHolds`: 3 books, `limit = 2` → 2 fetched, third left for next run.
  - `coversOfDroppedMonthsAreDeleted`: a cover file for an id in no month file → deleted, `deleted == 1`.
  - `BookExtractorTest`: existing cover assertion now reads `bnCover`; `cover` null.
- [ ] **Step 2: Run** `./gradlew :releases:test` — Expected: FAIL (CoverStep unresolved).
- [ ] **Step 3: Implement** as specified above.
- [ ] **Step 4: Run** `./gradlew :releases:test` — Expected: PASS.
- [ ] **Step 5: Commit** `feat(releases): publish New books covers on Pages`.

### Task 2: Apps — New books show the published cover

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/data/releases/ReleaseModels.kt:61-71` (`listCover: String?` = `cover`; delete `openLibraryCover` if unused)
- Modify: `shared/.../ui/releases/ReleaseBookViewModel.kt` (`coverUrl = book.cover`), `ReleaseGenreScreen.kt` and any other `listCover` caller (null → `BookCover` generated cover)
- Modify: `web/src/releases/releasesClient.ts:95-110` (`listCover(b): string | null` = `b.cover ? nationalLibraryCover(b.cover, 240) : null`; drop `openLibraryCover` if unused)
- Modify: `web/src/releases/ReleaseDialog.tsx:54` (`book.cover` → `nationalLibraryCover(…, 480)`; else https lookup cover; else null)
- Modify: `web/src/releases/ReleaseCover.tsx` / `ReleasesPage.tsx` callers to accept null
- Test: `ReleasesViewModelsTest`, `web/src/releases/ReleaseDialog.test.tsx`, `web/src/releases/releases.test.ts` (or the client's test)

`nationalLibraryCover` stays: it leaves non-BN addresses unchanged and still helps until the job has run.

- [ ] **Step 1: Failing tests**
  - Kotlin `aBookWithoutACoverHasNoListCover`: `ReleaseBook(cover = null).listCover == null` (today: an Open Library URL).
  - Web `listCoverIsThePublishedCoverOrNone`: `listCover({cover: 'https://marioruidacosta.github.io/MyBooks/releases/covers/7.jpg'})` equals that address; `listCover({cover: null})` is `null`.
  - Web dialog: no `covers.openlibrary.org` image when `cover` is null and lookup has none.
- [ ] **Step 2: Run** web `npx vitest run src/releases` and `./gradlew :shared:testAndroidHostTest --tests '*Releases*'` — Expected: FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** same — Expected: PASS.
- [ ] **Step 5: Commit** `feat: New books use the published cover`.

### Task 3: Android — cover keeper

**Files:**
- Create: `shared/src/commonMain/kotlin/com/mcosta/mybooks/data/covers/CoverKeeper.kt`
- Modify: `shared/.../data/BookRepository.kt` (`keepCovers`), `shared/.../AppContainer.kt` (wire + trigger)
- Test: `shared/src/commonTest/kotlin/com/mcosta/mybooks/data/covers/CoverKeeperTest.kt`

**Interfaces:**
- `fun isUnreliableCover(url: String?): Boolean` (top level, `CoverKeeper.kt`; Global Constraints definition).
- `fun keeperDownloadUrl(url: String): String` — BN → wsrv address (http form, URL-encoded); Pages → unchanged.
- `class CoverKeeper(http: HttpClient, store: CoverStore)` with `suspend fun keep(url: String): String?` — downloads, requires 200 and `Content-Type` `image/*` and non-empty body, returns `store.save(bytes)` (`cover:<file>`), else null.
- `BookRepository.keepCovers(keeper: CoverKeeper, limit: Int = 20): Int` — books with `isUnreliableCover(coverUrl)`, one at a time; on success re-read the book by id and save it with only `coverUrl` changed (Review Focus 4); returns how many were kept. A `Mutex.tryLock` guard: a pass already running → return 0 (Review Focus 5).
- `AppContainer`: `fun keepCovers()` launches `repository.keepCovers(keeper)` in `applicationScope`; called at the end of `start()` and after a book is added (pass `onAdded` into `BookRepository` as `afterInsert: (() -> Unit)? = null`, invoked after `dao.insert` when `isUnreliableCover`).

- [ ] **Step 1: Failing tests** (Ktor `MockEngine`, `FakeBookDao`, temp `CoverStore`)
  - `unreliableLinksAreBnAndPagesCoversOnly`: true for `https://rnod.bnportugal.gov.pt/ImagesBN/x` and `https://marioruidacosta.github.io/MyBooks/releases/covers/7.jpg`; false for `books.google.com`, `covers.openlibrary.org`, `cover:abc.jpg`, null.
  - `bnGoesThroughWsrv`: `keeperDownloadUrl("https://rnod.bnportugal.gov.pt/ImagesBN/w.aspx?doc=1&img=2")` == `"https://wsrv.nl/?url=http%3A%2F%2Frnod.bnportugal.gov.pt%2FImagesBN%2Fw.aspx%3Fdoc%3D1%26img%3D2&w=1000&output=jpg"`.
  - `aKeptCoverBecomesAPhoto`: BN-linked book, engine answers image/jpeg → book's `coverUrl` starts with `cover:`, file exists, other fields unchanged.
  - `aFailedDownloadKeepsTheLink`: engine 404 or `text/html` → `coverUrl` unchanged.
  - `ownPhotosAndOtherLinksAreLeftAlone`, `stopsAtTheLimit` (25 books, limit 20 → 20 requests).
- [ ] **Step 2: Run** `./gradlew :shared:testAndroidHostTest --tests '*CoverKeeper*'` — Expected: FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** same — Expected: PASS.
- [ ] **Step 5: Commit** `feat(android): keep BN covers as own photos`.

### Task 4: Web — cover keeper

**Files:**
- Create: `web/src/covers/keepCovers.ts`, `web/src/covers/keepCovers.test.ts`
- Modify: `web/src/App.tsx` (near the `CoverContext.Provider`, line ~774: run on load and on `store.onLocalChange`)

**Interfaces:**
- `isUnreliableCover(url: string | null): boolean`, `keeperDownloadUrl(url: string): string` — same rules and wsrv address as Task 3.
- `keepCovers(store: LibraryStore, owner: string, storage: CoverStorage, fetchImage: (url: string) => Promise<Blob | null> = fetchCoverImage, limit = 20): Promise<number>` — for each book (`store.books()`) with an unreliable `cover_url`: fetch, `shrinkToJpeg`, `uploadCover(owner, id, jpeg, store, storage)`; failure leaves the book. Module-level single-flight guard.
- `fetchCoverImage(url)`: `fetch(keeperDownloadUrl(url))`, ok and `image/*` → blob, else null.

- [ ] **Step 1: Failing tests** (fake store/storage as in `coverUpload.test.ts`)
  - same unreliable/wsrv cases as Task 3.
  - `aKeptCoverBecomesAPhoto`: `cover_url` becomes `'photo'`, upload path `covers/<owner>/<id>.jpg`.
  - `aFailedFetchKeepsTheLink`, `ownPhotosAndOtherLinksAreLeftAlone`, `stopsAtTheLimit`, `oneRunAtATime` (two calls at once → each book fetched once).
- [ ] **Step 2: Run** `npx vitest run src/covers/keepCovers.test.ts` — Expected: FAIL.
- [ ] **Step 3: Implement**, then mount in `App.tsx` (only when `covers` is set: signed in).
- [ ] **Step 4: Run** `bash $SP/webgate.sh` — Expected: all web tests pass, typecheck and lint clean.
- [ ] **Step 5: Commit** `feat(web): keep BN covers as own photos`.

### Task 5: Gates, docs, rollout hand-off

- [ ] Run `bash $SP/androidgate.sh` and `bash $SP/webgate.sh` — Expected: both green.
- [ ] `docs/releases-setup.md`: one paragraph on covers (where they are published, retried nightly, deleted with their month; a rebuild refetches all).
- [ ] Commit `docs: releases covers`.
- [ ] Final whole-branch review, fix findings and minors, then ask the user for: push + PR + merge here; copy `releases/` to `MyBooks` (PR); then the Rebuild run; then install.
