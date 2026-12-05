# Sign-in Required Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Libravio on Android (and the iPhone shell) can only be used with a signed-in account, keeps working offline with that account's library, and no longer has a no-account library.

**Architecture:** One gate in `App` (shared Compose root) decides from `AuthService.session` between the launch paper, the sign-in screen and the app. The no-account library (`LibraryId.Local`) stays only as an empty internal placeholder that `Libraries` needs while signed out: it is emptied at start, never shown, and every path that moved books into or out of it is deleted. The 7-day idle sign-out waits for a connection.

**Tech Stack:** Kotlin Multiplatform, Compose Multiplatform 1.12, Room, supabase-kt, Robolectric (`androidApp/src/test`, `shared/src/androidHostTest`), `commonTest`; Python for the public-pages check.

**Spec:** `docs/superpowers/specs/2026-12-04-sign-in-required-design.md`

## Global Constraints

- No screen of the app is reachable without `SessionState.SignedIn`; the gate relies only on `AuthService.session` (never a network check). `RefreshFailure` with a stored session already maps to `SignedIn` (`SupabaseSocial`), which is what keeps offline use signed in.
- `Loading` never shows the sign-in screen.
- The community profile stays optional after sign-in.
- Visible texts use `APP_NAME`; internal names keep "mybooks".
- App id `com.mcosta.mybooks.ng`; no change to the website, the server or sync.
- Never weaken TLS; never use the service_role key; secrets stay in `local.properties` / GitHub secrets.
- Gates: `quickgate.sh` / single-class Gradle runs while working; `webgate.sh` and `androidgate.sh` before the final review. Check how matchers resolve before slow Robolectric runs; batch fixes.

## Review Focus

1. **Relaunch offline with an expired token.** The app must open on the library, not the sign-in screen. Pinned by `loadingShowsNeither` and `signedInShowsTheLibrary` (Task 3) and the existing `RefreshFailure` mapping; the reviewer checks no new code reads the network to decide.
2. **An upgrade from the old single-database layout still unfinished.** `mybooks.db` holds an account's books then and must survive. Pinned by `notEmptiedWhileAnUpgradeIsPending` (Task 2).
3. **Idle for 7 days, offline, then online.** No sign-out while offline; it happens once the connection is back. Pinned by `idleOfflineWaitsForTheConnection` and `idleEndsOnceOnline` (Task 1).
4. **An ebook opened from another app while signed out.** It is added after sign-in, not lost. Pinned by `anOpenedEbookWaitsForSignIn` (Task 3).
5. **"Remove" on sign-out with offline changes not sent yet.** The existing warning must still appear; nothing in this plan may bypass `prepareSignOut`. Pinned by the existing `AccountViewModelTest` sign-out tests, which must stay green unchanged.

---

### Task 1: The idle sign-out waits for a connection

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/social/IdleSession.kt`
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/AppContainer.kt` (the `IdleSession(...)` construction; a `connectivityRestored()` that also re-checks idle)
- Modify: `androidApp/src/main/kotlin/com/mcosta/mybooks/MyBooksApp.kt` (the `followConnectivity` callback calls `container.connectivityRestored()`; the `online` source)
- Test: `shared/src/commonTest/kotlin/com/mcosta/mybooks/social/IdleSessionTest.kt`

**Interfaces:**
- Produces: `IdleSession(..., online: () -> Boolean = { true }, end: ...)`; `AppContainer(..., isOnline: () -> Boolean = { true })` and `fun AppContainer.connectivityRestored()` (calls `sync?.connectivityRestored()` and launches `idleSession?.endIfIdle()`).

- [ ] **1. Failing tests** in `IdleSessionTest`:
  - `idleOfflineWaitsForTheConnection`: signed in, last use 8 days ago, `online = { false }` → `endIfIdle()` returns false, `end` not called, and the last use is NOT refreshed (a later `opened()` offline must not count as use either).
  - `idleEndsOnceOnline`: same, then `online` flips to true → `endIfIdle()` returns true, `end` called once, `expired.value == true`.
- [ ] **2. Run** `./gradlew :shared:testAndroidHostTest --tests '*IdleSessionTest'` (commonTest runs in host tests). Expected: compile failure (no `online` parameter).
- [ ] **3. Implement:** `endIfIdle()` returns false before `end()` when `!online()`; `opened()` doesn't `markUsed()` when idle and offline (same rule as `left()`). Wire `isOnline` in `MyBooksApp` from `ConnectivityManager` (active network with `NET_CAPABILITY_VALIDATED`), and `followConnectivity` → `container.connectivityRestored()`.
- [ ] **4. Run** the same command. Expected: PASS, the other `IdleSessionTest` cases unchanged and green.
- [ ] **5. Commit:** "The idle sign-out waits for a connection".

### Task 2: The no-account library goes

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/library/Libraries.kt` (delete `AddBooksOffer`, `offerPhoneBooks`, `addPhoneBooks`, `notNow`, `phoneBooks`, `moveToPhoneAndRemove`, `retryMovesToPhone`, pending-move storage; add `emptyNoAccountLibrary`)
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/library/LibrarySessions.kt` (delete `OnSignOut.MOVE_TO_PHONE` and the `beforeSync` parameter)
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/AppContainer.kt` (`start()`: call `emptyNoAccountLibrary` when no upgrade is pending; no `retryMovesToPhone`)
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/social/AccountViewModel.kt` (`deleteAccount` → `OnSignOut.REMOVE`; drop `canAddPhoneBooks`, `askAddPhoneBooks`, `addPhoneBooksQuestion`), `AccountScreen.kt` (their UI)
- Delete: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/social/AddPhoneBooksDialog.kt` (holds `PhoneBooksPrompts`), `shared/src/commonTest/kotlin/com/mcosta/mybooks/library/LibrariesOfferTest.kt`
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/App.kt` (drop `PhoneBooksPrompts`)
- Test: `shared/src/commonTest/kotlin/com/mcosta/mybooks/library/LibrariesTest.kt`, `shared/src/commonTest/kotlin/com/mcosta/mybooks/ui/social/AccountViewModelTest.kt`

**Interfaces:**
- Produces: `suspend fun Libraries.emptyNoAccountLibrary()`: under the lock, deletes the no-account library's database and folders (through the same `delete`/`LibraryFiles` paths the account libraries use) and leaves an empty one in their place; a no-op while `awaitUpgrade` holds pending accounts. Pending moves recorded by an older version are dropped and their account libraries removed.
- Consumes: nothing new.

- [ ] **1. Failing tests:**
  - `LibrariesTest.noAccountLibraryIsEmptiedAtStart`: no-account library with 2 books → `emptyNoAccountLibrary()` → it has 0 books; an account library's books are untouched.
  - `LibrariesTest.notEmptiedWhileAnUpgradeIsPending`: `awaitUpgrade(setOf(Account("u1")))` then `emptyNoAccountLibrary()` → the no-account library still has its 2 books.
  - `LibrariesTest.leftoverMovesAreDroppedWithTheirLibraries`: a pending move for `Account("gone")` stored as an older version stored it → after `emptyNoAccountLibrary()` that account's library is deleted and no pending move remains.
  - `AccountViewModelTest.deleteAccountRemovesItsLibrary`: delete → `sessions.signOut` called with `OnSignOut.REMOVE`; the no-account library gains no books.
- [ ] **2. Run** `./gradlew :shared:testAndroidHostTest --tests '*LibrariesTest' --tests '*AccountViewModelTest'`. Expected: compile failure (`emptyNoAccountLibrary` missing), then the delete test failing on `MOVE_TO_PHONE`.
- [ ] **3. Implement** as in Interfaces; delete the listed code and tests; fix the compile errors it leaves (Settings and Account screens, tests that used the offer).
- [ ] **4. Run** `bash $SP/androidgate.sh`. Expected: `ANDROID GATE OK`.
- [ ] **5. Commit:** "The no-account library goes".

### Task 3: The sign-in gate

**Files:**
- Create: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/social/SignInGate.kt`
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/App.kt` (the gate wraps the `key(space)` block; the launch intro stays over everything)
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/MyBooksNavHost.kt` (delete the `SessionExpiredDialog` block; the Settings account row label becomes "Your account")
- Delete: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/social/SessionExpiredDialog.kt`, `androidApp/src/test/kotlin/com/mcosta/mybooks/SessionExpiredDialogTest.kt`
- Modify: `androidApp/build.gradle.kts` (release build fails when `SUPABASE_URL` or `SUPABASE_ANON_KEY` is blank)
- Modify: `androidApp/src/test/kotlin/com/mcosta/mybooks/LaunchIntroUiTest.kt`, `LibrarySwitchUiTest.kt`, `BookNerdConversationTest.kt` (start signed in where they show the app)
- Test: `androidApp/src/test/kotlin/com/mcosta/mybooks/SignInGateUiTest.kt`

**Interfaces:**
- Produces: `@Composable fun SignInGate(container: AppContainer, content: @Composable () -> Unit)`:
  - `container.social == null` → full-screen text "This build has no server settings." and nothing else;
  - `Loading` → the app's paper background only;
  - `SignedOut` → `SignInScreen` full screen, no back arrow (`onBack` = finish/leave the app), notice "Sign in again to sync" when the active library's sync is `SyncStatus.SignInAgain` or `idleSession.expired` is true (calls `idle.dismissExpired()` once signed in);
  - `SignedIn(userId)` → `content()` once `libraries.active.value.id == LibraryId.Account(userId)`, the paper background until then.
- Consumes: Task 2 (no `PhoneBooksPrompts`).

- [ ] **1. Failing tests** in `SignInGateUiTest` (a `FakeSocial` session; the `App` composable with a real `AppContainer`, as `LibrarySwitchUiTest` builds it):
  - `signedOutShowsOnlySignIn`: the "Email" field and "Send code" exist; the home title `APP_NAME` from `HomeScreen` and the bottom navigation don't.
  - `loadingShowsNeither`: session `Loading` → neither the email field nor the home screen.
  - `signedInShowsTheLibrary`: session `SignedIn("u1")` → the home screen, on `LibraryId.Account("u1")`.
  - `anOpenedEbookWaitsForSignIn`: signed out, `openRoute = Routes.addEbook(id)` → sign-in shown and `onOpened` not called; switch the session to `SignedIn` → the Add-ebook screen shows and `onOpened` was called once.
  - `sessionRejectedShowsSignInAgain`: signed in, then the session goes `SignedOut` while the library's sync is `SignInAgain` → sign-in with the text "Sign in again to sync".
  - `noServerSettingsBlocksTheApp`: container without social → the text "This build has no server settings." and no home screen.
  Before running: print the semantics tree once in the first test to confirm the matchers (home title and bottom bar tags).
- [ ] **2. Run** `./gradlew :androidApp:testDebugUnitTest --tests '*SignInGateUiTest'`. Expected: compile failure (`SignInGate` missing).
- [ ] **3. Implement** `SignInGate` and use it in `App`; delete `SessionExpiredDialog`; rename the Settings row; in `androidApp/build.gradle.kts`, a release-variant check that fails the build with "SUPABASE_URL and SUPABASE_ANON_KEY must be set for a release build" (no value printed).
- [ ] **4. Run** the same command, then `bash $SP/androidgate.sh`. Expected: PASS, then `ANDROID GATE OK`.
- [ ] **5. Commit:** "Sign-in gate: no app without an account".

### Task 4: Deleting the account offers a backup first

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/social/AccountScreen.kt` (the delete confirmation), `AccountRoute.kt` and `MyBooksNavHost.kt` (pass `onSaveBackup`)
- Test: `androidApp/src/test/kotlin/com/mcosta/mybooks/AccountDeleteUiTest.kt`

**Interfaces:**
- Produces: `AccountScreen(..., onSaveBackup: () -> Unit)`; the NavHost passes the Settings export (`SettingsViewModel.export()` from the same library) so the file is `libravio-backup-<date>.zip`.

- [ ] **1. Failing test** `AccountDeleteUiTest.deleteConfirmationOffersABackup`: open the delete confirmation → its text says the account and its books on this phone will be deleted; a "Save a backup first" button exists; clicking it calls `onSaveBackup` once and keeps the dialog open; "Delete" still calls `deleteAccount`.
- [ ] **2. Run** `./gradlew :androidApp:testDebugUnitTest --tests '*AccountDeleteUiTest'`. Expected: FAIL (no button).
- [ ] **3. Implement** the button and the new confirmation text.
- [ ] **4. Run** the same command. Expected: PASS.
- [ ] **5. Commit:** "Deleting the account offers a backup first".

### Task 5: The widget while signed out

**Files:**
- Modify: `androidApp/src/main/kotlin/com/mcosta/mybooks/widget/ReadingWidget.kt` (`views(context, summary, signedIn: Boolean = true, cover)`; `follow` combines the summaries with `container.social?.auth?.session`)
- Test: `androidApp/src/test/kotlin/com/mcosta/mybooks/widget/ShelfWidgetTest.kt`

- [ ] **1. Failing test** `signedOutShowsSignIn`: `views(context, summaryWith2Books, signedIn = false)` → label "Sign in to Libravio" (via `APP_NAME`), no cover visible, no challenge line; the click opens the app with no route.
- [ ] **2. Run** `./gradlew :androidApp:testDebugUnitTest --tests '*ShelfWidgetTest'`. Expected: compile failure.
- [ ] **3. Implement.**
- [ ] **4. Run** the same command. Expected: PASS.
- [ ] **5. Commit:** "The widget asks to sign in".

### Task 6: Public texts say an account is required

**Files:**
- Modify: `scripts/check-public-pages.py` (flags `without an account` and `(optional)` / `optional` within the same line as `account`, case-insensitive, in the files it reads)
- Modify: `store-listing/README.md` (the source of the store texts; `store-listing/paste/*` is regenerated from it by `node store-listing/check-listing.mjs`, never edited by hand), `store-listing/source/*.html` if they say it; `docs/privacy.html`; `docs/play-release.md` (Data safety: "With an account (required)"; App access: all functionality needs sign-in, with the review mailbox's steps; quoted store texts); any other `docs/*.html` the check flags
- Test: the check itself

- [ ] **1. Failing check:** add the rule; run `python scripts/check-public-pages.py`. Expected: hits in `store-listing/paste/en-full.txt` ("works without an account", "(OPTIONAL)") and `docs/privacy.html`.
- [ ] **2. Rewrite** each hit: the account is required and keeps the library on all devices; the Android app works offline once signed in. Portuguese texts in European Portuguese. Short description 80 characters at most, full description 4000.
- [ ] **3. Run** `node store-listing/check-listing.mjs` (Node 22 from devtools; regenerates `paste/`), then `python scripts/check-public-pages.py`. Expected: the listing script reports every field within its limit, then `PUBLIC PAGES OK`.
- [ ] **4. Commit:** "Public texts: an account is required".
