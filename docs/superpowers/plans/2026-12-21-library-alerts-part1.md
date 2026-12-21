# Library alerts, part 1: new editions and favourite publishers

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The bell (and Android's phone notifications) tell about new editions of the library's books and new books from favourite publishers.

**Architecture:** Both apps already build the bell from pure functions over the newest finished month of New in Portugal (`allNotices` in Kotlin and TypeScript). Two rules are added there. Favourite publishers are a synced preference that shares its storage class and page with favourite authors. No server or database change.

**Tech Stack:** Kotlin Multiplatform, Compose, JUnit/Robolectric; React 18, TypeScript, Vitest.

**Spec:** `docs/superpowers/specs/2026-12-21-library-alerts-design.md` (part 1 only; prices are a second plan)

## Global Constraints

- Android and the website have the same rules, ids and texts.
- "Already in your library" does not change on any screen. No new recommendation screen; Home's suggestions do not change.
- Texts: `New edition of "T" · Publisher` (without ` · Publisher` when none is stated); `4 new books from A, B and 2 more`; `1 new book from A`.
- Ids: `edition:<isbn>`, `publishers:<month>`. Preference key: `publishers.favourites`, one name per line.
- Both kinds go to the phone's notification bar, each with its own switch, on until turned off.
- LF line endings. Commit trailer: `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- Gradle prefix, called `$G` below: `./gradlew --max-workers=1 -Dorg.gradle.jvmargs=-Xmx2g -Pkotlin.compiler.execution.strategy=in-process`. Never run Gradle and the web checks at the same time. Run lint in its own Gradle call.
- Write all of a task's tests before its first Gradle run. A compile error naming the missing symbols counts as the failing run.

## Review Focus

- The same ISBN listed twice in a month: one row (two rows with one id crash Android's list). Task 1, Task 3.
- A listed book or library book without an author: a title alone never makes a new edition. Task 1, Task 3.
- New in Portugal unreachable: the bell still shows everything else. Task 1, Task 3.
- A publisher written differently ("Tinta-da-China", "Tinta da China", "[Tinta-da-china]"): the same publisher. Task 1, Task 3.
- An edition no longer in the list when its row is tapped (website): New in Portugal opens normally, without a dialog. Task 4.

---

### Task 1: Android rules and data

**Files** (under `shared/src/commonMain/kotlin/com/mcosta/mybooks/`):
- Create: `data/FavouriteNames.kt`, `data/FavouritePublishers.kt`
- Modify: `data/FavouriteAuthors.kt`, `domain/SearchKey.kt`, `data/authors/CatalogBooks.kt`, `data/releases/ReleasesRepository.kt`, `notifications/Notices.kt`, `notifications/NoticeSource.kt`, `notifications/NoticeCenter.kt`, `notifications/NoticeSwitches.kt`, `sync/LibraryPrefs.kt`, `library/LibrarySpace.kt`, `AppContainer.kt`, `ui/MyBooksNavHost.kt` (`noticeRoute` only), `ui/notifications/NoticesScreen.kt` (`icon()` only)
- Test (under `shared/src/commonTest/kotlin/com/mcosta/mybooks/`): `notifications/NoticesTest.kt`, `notifications/NoticeCenterTest.kt`, `data/FavouritePublishersTest.kt` (new), `data/releases/ReleasesRepositoryTest.kt`, `sync/LibraryPrefsTest.kt`

**Interfaces — produces:**
- `open class FavouriteNames(val key: String, private val sameName: (String) -> String, prefs: Preferences?, onChanged: (suspend (String) -> Unit)? = null, scope: CoroutineScope = …)` with today's `FavouriteAuthors` members (`names`, `add`, `remove`, `stored`, `reload`, `pulled`). `FavouriteAuthors` and `FavouritePublishers` extend it, keep the `(prefs, onChanged, scope)` constructor and have a `KEY` constant.
- `fun publisherMatchKey(name: String): String` in `SearchKey.kt`: `searchKey`, split on `nonNameChars`, words kept in order, joined by a space.
- `LibraryIndex.hasIsbn(isbn: String): Boolean`, and `LibraryIndex.copies(title: String, authors: String): List<Book>`: the books `contains` would match by title and first author; empty when `authors` has no first author.
- `suspend fun ReleasesRepository.latestFinished(): MonthBooks?`: the newest `complete` month and its books; null when none is complete.
- `NoticeKind.EDITION`, `NoticeKind.FAVOURITE_PUBLISHER`; `NoticeTarget.Release(month: String, id: String)`, which `noticeRoute` sends to `Routes.releaseBook(month, id)`. Both kinds use `Icons.Filled.NewReleases`.
- `NoticeInputs.favouritePublishers: List<String> = emptyList()` (last); `NoticeSource(…, releases, favouritePublishers: () -> List<String> = { emptyList() })`.
- `NoticeCenter(…, zone, dispatcher: CoroutineDispatcher = Dispatchers.Default)`.
- `NoticeSwitches.Switch.EDITIONS("notify.editions", "New editions", "When New in Portugal has a new edition of a book in your library.")` and `PUBLISHERS("notify.publishers", "Favourite publishers", "New books from your favourite publishers in New in Portugal.")`, after `AUTHORS`.
- `LibrarySpace.favouritePublishers`, `AppContainer.favouritePublishers`; `LibraryPrefs(…, favouriteAuthors, favouritePublishers: FavouritePublishers? = null)`.

- [ ] **Step 1: Write the notice tests in `NoticesTest.kt`** (extend `inputs()` with `publishers: List<String> = emptyList()`)

```kotlin
private val now = at("2026-12-07T10:00")
private fun release(id: String, title: String, author: String = "Eça de Queirós", isbn: String = "978000000000$id", publisher: String? = null, year: Int? = 2026, cover: String? = null) =
    ReleaseBook(id = id, isbn = isbn, title = title, authors = listOf(author).filter { it.isNotEmpty() }, publisher = publisher, year = year, cover = cover)
private val maias = Book(id = 4, isbn = "9789720000001", title = "Os Maias", authors = "Eça de Queirós", publishedYear = 2001, coverUrl = "https://c/mine.jpg", status = ReadingStatus.WISHLIST)
private fun told(library: List<Book>, vararg month: ReleaseBook, authors: List<String> = emptyList(), publishers: List<String> = emptyList()) =
    notices(inputs(library = library, releases = mapOf("2026-11" to month.toList()), favourites = authors, publishers = publishers), empty, now, zone)

@Test
fun aNewEditionOfABookYouHave() {
    val n = told(listOf(maias), release("1", "Os Maias: episódios da vida romântica", publisher = "[Porto Editora]", cover = "https://c/new.jpg")).single()
    assertEquals(listOf("edition:9780000000001", "New edition of \"Os Maias\" · Porto Editora"), listOf(n.id, n.text))
    assertEquals(NoticeKind.EDITION, n.kind)
    assertEquals(NoticeTarget.Release("2026-11", "1"), n.target)
    assertTrue(n.phone)
    assertEquals(NoticeBook("Os Maias", "Eça de Queirós", "https://c/new.jpg"), n.book)
    // No publisher and no cover: the library copy's own cover.
    val plain = told(listOf(maias), release("2", "Os Maias", publisher = "[s.n.]")).single()
    assertEquals("New edition of \"Os Maias\"", plain.text)
    assertEquals(NoticeBook("Os Maias", "Eça de Queirós", "https://c/mine.jpg", 4), plain.book)
}

@Test
fun anEditionYouHaveIsNotNewAndOneListedTwiceIsToldOnce() {
    val second = maias.copy(id = 5, isbn = "9789720000002")
    assertEquals(emptyList(), told(listOf(maias, second), release("1", "Os Maias", isbn = "9789720000002")))
    assertEquals(1, told(listOf(maias, second), release("1", "Os Maias"), release("2", "Os Maias", isbn = "9780000000001")).size)
}

@Test
fun withoutAnIsbnOnlyALaterYearIsANewEdition() {
    val old = maias.copy(isbn = null)
    assertEquals(1, told(listOf(old), release("1", "Os Maias", year = 2026)).size)
    assertEquals(emptyList(), told(listOf(old), release("1", "Os Maias", year = 2001)))
    assertEquals(emptyList(), told(listOf(old), release("1", "Os Maias", year = null)))
    assertEquals(emptyList(), told(listOf(old.copy(publishedYear = null)), release("1", "Os Maias")))
    assertEquals(emptyList(), told(listOf(old, old.copy(id = 5, publishedYear = 2026)), release("1", "Os Maias")))
}

@Test
fun aTitleWithoutAnAuthorIsNeverANewEdition() {
    assertEquals(emptyList(), told(listOf(maias.copy(title = "Poesia", authors = "")), release("1", "Poesia", author = "")))
}

@Test
fun favouritePublishersNewBooksHoweverWritten() {
    val month = arrayOf(
        release("1", "Um", "A", publisher = "Tinta-da-china"), release("2", "Dois", "B", publisher = "[Tinta da China]"),
        release("3", "Três", "C", publisher = "Antígona"), release("4", "Os Maias", isbn = "9789720000001", publisher = "Antígona"),
        release("5", "Quatro", "Afonso Cruz", publisher = "Antígona"), release("6", "Cinco", "D", publisher = "[s.n.]"),
    )
    val all = told(listOf(maias), *month, authors = listOf("Afonso Cruz"), publishers = listOf("Tinta-da-China", "Antigona")).associateBy { it.id }
    assertEquals(setOf("authors:2026-11", "publishers:2026-11"), all.keys)     // a book of both is told under its author
    val n = all.getValue("publishers:2026-11")
    assertEquals("3 new books from Tinta-da-China and Antigona", n.text)
    assertEquals(listOf(NoticeKind.FAVOURITE_PUBLISHER, NoticeTarget.Releases("2026-11"), true, "Um"), listOf(n.kind, n.target, n.phone, n.book?.title))
    assertEquals("1 new book by Afonso Cruz", all.getValue("authors:2026-11").text)
    assertEquals("1 new book from Antigona", told(emptyList(), month[2], publishers = listOf("Antigona")).single().text)
    val more = told(emptyList(), *month.take(3).toTypedArray(), release("7", "Sete", "E", publisher = "Caminho"), publishers = listOf("Tinta-da-China", "Antigona", "Caminho"))
    assertEquals("4 new books from Tinta-da-China, Antigona and 1 more", more.single().text)
}
```

- [ ] **Step 2: Write the data tests**
  - `FavouritePublishersTest.favouritesAreAddedOnceHoweverWritten`: adding `" Tinta-da-china "`, `"Tinta da China"`, `"  "`, `"Antígona"` leaves `["Tinta-da-china", "Antígona"]`, stored under `"publishers.favourites"` as `"Tinta-da-china\nAntígona"`; `remove("ANTIGONA")` leaves the first.
  - `LibraryPrefsTest.favouritePublishersSync`: with a `FavouritePublishers`, `keys` contains `"publishers.favourites"`, `get` returns the stored text, and `set(key, "Caminho")` updates `names` and is not reported as a change.
  - `ReleasesRepositoryTest.latestFinishedIsTheNewestCompleteMonth`: with the file's existing fake index, returns the newest month whose `complete` is true, with its books.
  - `NoticeCenterTest.newInPortugalIsReadForAnyLibrary`: with a repository built as in `ReleasesRepositoryTest`, a library of one book and no favourites gives `releases` one month; an empty library without favourites gives an empty map and makes no request; a repository whose requests fail gives an empty map and still returns the library.

- [ ] **Step 3: Run them and see them fail**

Run: `$G :shared:testAndroidHostTest --tests "*.NoticesTest" --tests "*.NoticeCenterTest" --tests "*.FavouritePublishersTest" --tests "*.LibraryPrefsTest" --tests "*.ReleasesRepositoryTest"`
Expected: compilation fails with unresolved references to the names under Produces.

- [ ] **Step 4: Implement the data classes, wiring and source.** `NoticeSource` loads `releases.latestFinished()` when the library, the favourite authors or the favourite publishers are not empty. `LibrarySpace.open()` reloads the new favourites beside the authors.

- [ ] **Step 5: Implement the two rules in `allNotices`.** One `LibraryIndex` serves all rules. In the two new rules a listed book is "in the library" when a library book has its ISBN or `copies` is not empty. For each month:
  1. **Edition:** the book has an ISBN that no library book has; `copies` is not empty; and either a copy has an ISBN, or the book's year is later than every copy's (all years known). Keep the first book per ISBN. `T`, title and authors come from the first copy. The cover is `shownCover`; without it, the row uses `copy.asNoticeBook()`. The publisher is `publisherKey()` unless `NOT_STATED`.
  2. **Publisher:** the book is not in the library, has no favourite author, and `publisherMatchKey(publisherKey())` equals a favourite's. Count, rank and name them as the authors' rule does (share that code), with the word `from`.

- [ ] **Step 6: Make `NoticeCenter.refresh` call `allNotices` inside `withContext(dispatcher)`**, since every library is now compared with about 1,100 books. Pass `Dispatchers.Unconfined` in the three `NoticeCenter(…)` calls of `androidApp/src/test/kotlin/com/mcosta/mybooks/NoticesBellUiTest.kt`, so Compose tests stay synchronous.

- [ ] **Step 7: Run Step 3's command again.** Expected: BUILD SUCCESSFUL, every test passed, the existing favourite-author tests unchanged.

- [ ] **Step 8: Commit** `feat(notifications): new editions and favourite publishers on Android (rules)`

---

### Task 2: Android screens

**Files:**
- Create: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/notifications/FavouriteNamesScreen.kt`
- Modify: `ui/notifications/FavouriteAuthorsScreen.kt`, `ui/notifications/NoticesScreen.kt`, `ui/settings/SettingsScreen.kt`, `ui/MyBooksNavHost.kt` (same source root), `androidApp/src/main/kotlin/com/mcosta/mybooks/alerts/NoticeWorker.kt`
- Test (under `androidApp/src/test/kotlin/com/mcosta/mybooks/`): `FavouritePublishersUiTest.kt` (new), `SettingsNoticesUiTest.kt`, `NoticesBellUiTest.kt`

**Interfaces:**
- Consumes: `FavouriteNames`, `FavouritePublishers`, `publisherMatchKey`, `ReleasesRepository.latestFinished()`, `ReleaseBook.publisherKey()`, `NOT_STATED`, `AppContainer.favouritePublishers`.
- Produces:
  - `FavouriteNamesScreen(favourites: FavouriteNames, known: Flow<List<String>>, words: FavouriteWords, onBack: () -> Unit)`: today's Favourite authors page with its texts, test tag and name key taken from `words`.
  - `FavouritePublishersScreen(favourites: FavouritePublishers, known: Flow<List<String>>, onBack: () -> Unit)`. `FavouriteAuthorsScreen` keeps its signature. Both are thin calls.
  - `fun publisherNames(names: List<String?>): List<String>`: each once by `publisherMatchKey` as first written, brackets trimmed, blanks and `[s.n.]` left out, sorted by `searchKey`.
  - `Routes.FAVOURITE_PUBLISHERS = "favourite-publishers"`.
  - `NoticesScreen(…, onOpenFavouriteAuthors, onOpenFavouritePublishers: () -> Unit, now)`; `SettingsScreen(…, onOpenFavouritePublishers: (() -> Unit)? = null)`.

Publisher page texts: title `Favourite publishers`; intro `The bell tells you when New in Portugal has new books from one of them that aren't in your library.`; field `Publisher`; tag `favourite-publisher-input`; empty `No favourite publishers yet. Type a name above.`

- [ ] **Step 1: Write the failing tests**
  - `FavouritePublishersUiTest.picksAKnownOneTypesANameAndRemovesOne`: `FavouriteAuthorsUiTest`'s steps with known `["Antígona", "Tinta-da-china"]`; typing `tinta da` offers `Tinta-da-china`; the typed name is `Relógio D'Água`; the final list is `["Relógio D'Água"]`.
  - `FavouritePublishersUiTest.publisherNamesAreListedOnce`: `publisherNames(listOf("[Antígona]", "Antigona", null, "[s.n.]", " ", "Caminho"))` equals `["Antígona", "Caminho"]`.
  - `SettingsNoticesUiTest`: add `"New editions"` and `"Favourite publishers"` to the switch labels; clicking `Choose favourite publishers` calls its callback.
  - `NoticesBellUiTest`: the page's foot has `Favourite publishers`, which calls its callback; tapping an edition row passes `NoticeTarget.Release` to `onOpen`; `noticeRoute(NoticeTarget.Release("2026-11", "1"))` equals `"releases/2026-11/book/1"`.

- [ ] **Step 2: Run them and see them fail**

Run: `$G :androidApp:testDebugUnitTest --tests "*.FavouritePublishersUiTest" --tests "*.FavouriteAuthorsUiTest" --tests "*.SettingsNoticesUiTest" --tests "*.NoticesBellUiTest"`
Expected: compilation fails on the new names.

- [ ] **Step 3: Implement.**
  - The nav host builds `known` from the library's publishers plus those of `releases.latestFinished()`. If that fails, the library's alone.
  - The notifications page's foot shows both buttons side by side, wrapping when narrow. Settings shows `Choose favourite publishers` under `Choose favourite authors`.
  - The worker's channel description becomes `Your year in review, friends, reading reminders, new editions, and favourite authors and publishers`.

- [ ] **Step 4: Run Step 2's command again.** Expected: BUILD SUCCESSFUL.

- [ ] **Step 5: Commit** `feat(notifications): favourite publishers page and switches on Android`

---

### Task 3: Website rules and data

**Files** (under `web/src/`):
- Create: `notifications/favouriteNames.ts`, `notifications/favouritePublishers.ts`, `notifications/noticeCenter.test.ts` (if there is none)
- Modify: `notifications/favouriteAuthors.ts`, `notifications/notices.ts`, `notifications/noticeCenter.ts`, `notifications/NotificationsPage.tsx` (`ICONS` only), `text/keys.ts`, `releases/releases.ts` (export `cleanPublisher`), `App.tsx` (target `release`)
- Test: `notifications/notices.test.ts`, `notifications/Bell.test.tsx` (inputs helper)

**Interfaces — produces:**
- `parseNames(value)` and `withName(names, name, sameName)` in `favouriteNames.ts`. `favouriteAuthors.ts` keeps its exports, built on them.
- `favouritePublishers.ts`: `FAVOURITE_PUBLISHERS = 'publishers.favourites'`, `favouritePublishers(store): string[]`, `withPublisher(names, name): string[]`, `publisherNames(names: (string | null)[]): string[]` (as Android's).
- `text/keys.ts`: `publisherMatchKey(name: string): string`; `copiesOf(library: Book[]): (title: string, authors: string) => Book[]`, keys worked out once, empty without a first author.
- `NoticeKind` gains `'edition' | 'favourite-publisher'`, both with the `favourite-author` icon. `NoticeTarget` gains `{ to: 'release'; month: string; id: string }`. `NoticeInputs` gains `favouritePublishers: string[]`.
- `latestFinished(client: ReleasesClient): Promise<{ month: string; books: ReleaseBook[] } | null>` in `noticeCenter.ts`.

- [ ] **Step 1: Write the failing tests.** Copy the five notice tests Task 1 added to `shared/src/commonTest/kotlin/com/mcosta/mybooks/notifications/NoticesTest.kt` into `notices.test.ts`, with the same names, inputs and expected texts (kinds `'edition'` and `'favourite-publisher'`, targets `{ to: 'release', month: '2026-11', id: '1' }` and `{ to: 'releases', month: '2026-11' }`). Add:
  - to `anEditionYouHave…`: a library book with `deleted: true` makes no edition;
  - `noticeCenter.test.ts` `newInPortugalIsReadForAnyLibrary`: the three cases of Android's test of that name, with a fake `ReleasesClient`;
  - `publisherNamesAreListedOnce`, with Android's input and result.

- [ ] **Step 2: Run them and see them fail**

Run: `cd web && npx vitest run src/notifications src/text`
Expected: the new tests fail; the others pass.

- [ ] **Step 3: Implement**, by Task 1's Steps 4 and 5. Use one ISBN set and one `copiesOf` for every rule in place of `findInLibrary` (it works out the whole library again for each listed book), with Task 1's meaning of "in the library". In `App.tsx`, `release` navigates to `/releases` for now.

- [ ] **Step 4: Run** `cd web && npx vitest run src/notifications src/text src/releases && npx tsc -b`
Expected: all pass, no type errors.

- [ ] **Step 5: Commit** `feat(notifications): new editions and favourite publishers on the website (rules)`

---

### Task 4: Website pages

**Files** (under `web/src/`):
- Create: `notifications/FavouriteNamesPage.tsx`, `notifications/FavouritePublishersPage.tsx`, `notifications/FavouritePublishersPage.test.tsx`
- Modify: `notifications/FavouriteAuthorsPage.tsx`, `notifications/NotificationsPage.tsx`, `releases/ReleasesPage.tsx`, `App.tsx`, `theme.css`
- Test: also `notifications/Bell.test.tsx`, `releases/ReleasesPage.test.tsx`

**Interfaces:**
- Consumes: Task 3's exports.
- Produces: `FavouritePublishersPage({ store, client = releasesClient() })`; `NotificationsPage({ onOpen, onFavouriteAuthors, onFavouritePublishers })`; `ReleasesPage` prop `show?: { month: string; id: string }`; route `/favourite-publishers`; `/releases` search `{ month?: string; book?: string }`.

- [ ] **Step 1: Write the failing tests**
  - `FavouritePublishersPage.test.tsx` `picksAKnownOneTypesANameAndRemovesOne`: Android's steps and names, the library giving `Antígona` and the client's newest finished month giving `Tinta-da-china`; `store.pref('publishers.favourites')` ends as `"Relógio D'Água"`.
  - The same file, `theListsFailingLeavesTheLibrarysPublishers`: with a client that rejects, typing `anti` still offers `Antígona`.
  - `Bell.test.tsx`: the button `Favourite publishers` calls its callback.
  - `ReleasesPage.test.tsx` `aBookAskedForOpensOnce`: `show={{ month: '2026-10', id: 'd' }}` opens a dialog with `Outubro`; after it is closed it stays closed; the kept month and filters are unchanged.
  - The same file, `aBookNoLongerListedOpensThePageAlone`: `show={{ month: '2026-10', id: 'gone' }}` shows the page and no dialog.

- [ ] **Step 2: Run** `cd web && npx vitest run src/notifications src/releases`. Expected: the new tests fail.

- [ ] **Step 3: Implement.** `FavouriteNamesPage` is today's page with its words, key and preference passed in, as on Android, with Task 2's publisher texts. `ReleasesPage` finds the book with `client.books(show.month)` and opens it with `setDetails`. `App.tsx` sends `release` to `/releases?month=…&book=…`. The notifications page's two buttons sit side by side, centred, wrapping when narrow.

- [ ] **Step 4: Run** `cd web && npx vitest run src/notifications src/releases && npx tsc -b && npx eslint src/notifications src/releases src/App.tsx src/text`
Expected: tests pass, no type errors, no lint errors and no new warnings.

- [ ] **Step 5: Commit** `feat(notifications): favourite publishers page and new editions open on the website`

---

### Task 5: Privacy text, looks and full checks

**Files:**
- Modify: `docs/privacy.html` (the "New in Portugal" entry)
- Create: `androidApp/src/test/kotlin/com/mcosta/mybooks/NoticesScreenshotTest.kt`

- [ ] **Step 1: Correct the privacy text.** Replace the entry's last sentence ("If you turn on the monthly notification, …") with: `Your device compares the newest list with your library to tell you about new editions and your favourite authors and publishers; your library is not sent anywhere for this.` Run `python scripts/check-public-pages.py`. Expected: exit 0.

- [ ] **Step 2: Android screenshots.** `NoticesScreenshotTest` follows `BrainshelfScreenshotTest`: for every `Look`, at 360 dp, it draws the notifications page (an edition row, a publishers row, an authors row; one read) and the Favourite publishers page (two names, and offers while typing) into `androidApp/build/screenshots/notices/`. Run it alone, then look at every picture: text readable, long rows wrapping, both foot buttons whole. Fix what is wrong.

- [ ] **Step 3: Website screenshots.** Run the site's `preview.html` with a notices sample that has the same rows, and photograph both pages at 390 px and 1280 px in every theme of `THEMES`. Look at every picture and fix what is wrong.

- [ ] **Step 4: Full checks, one after the other**
  1. `$G :shared:testAndroidHostTest :androidApp:testDebugUnitTest`: BUILD SUCCESSFUL
  2. `$G :androidApp:lintDebug`: BUILD SUCCESSFUL
  3. `$G :shared:compileKotlinIosArm64`: BUILD SUCCESSFUL
  4. `cd web && npx tsc -b && npx eslint . && npx vitest run && npm run check:reproducible`: no errors, no warnings beyond main's, all tests pass

- [ ] **Step 5: Commit** `docs(privacy): new editions and favourite publishers; notification screenshots`

Then stop. The push, the pull request, the phone backup and install, and the merge each need the owner's OK.
