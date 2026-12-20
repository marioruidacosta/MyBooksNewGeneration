# Brainshelf in the Libravio Android app Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Libravio's Android app gets Brainshelf (More → Brainshelf, after Quotes) with the website's game, board and account, on the live server; and the website's broken Bridge word lists are fixed first.

**Architecture:** Port the archived DailyTrio Android code (`C:\Users\mcosta\GIT\DailyTrio`, `shared/src/main/kotlin/com/mcosta/dailytrio/core` and `androidApp/src/main/kotlin/com/mcosta/dailytrio`) into Libravio's `shared/src/commonMain` under `com.mcosta.mybooks.brainshelf` (logic, client) and `com.mcosta.mybooks.ui.brainshelf` (screens). The client is built from Libravio's existing Supabase client and hangs off `SocialServices`. Identity features of the old app are not ported.

**Tech Stack:** Kotlin Multiplatform, Compose Multiplatform, supabase-kt 3.8 + Ktor 3.6, kotlinx-serialization, kotlinx-datetime, JUnit/Robolectric; web: Vite/Vitest.

**Spec:** `docs/superpowers/specs/2026-12-20-brainshelf-android-design.md`

## Global Constraints

- No server or database change; the Android client uses `functions/v1/brainshelf-play` and the RPCs `brainshelf_board_today(p_limit)`, `brainshelf_board_all_time(p_limit)`, `brainshelf_my_stats()`.
- Not ported: sign-in, username/avatar/photo screens, nudity check (LiteRT), report/block, delete account, splash, launcher icon, Version.
- Visible text: "Brainshelf"; More row title `Brainshelf`, detail `Five daily puzzles and the board`; hint `Make a community profile to appear on the board`.
- Share link `https://marioruidacosta.github.io/MyBooksNewGeneration/app/brainshelf`.
- Game behaviour unchanged: ported tests keep their cases; only names, imports, java.time→kotlinx-datetime and dropped-feature cases change.
- Free only; no new dependency beyond what `gradle/libs.versions.toml` already lists.
- LF line endings (Python edits with `newline=''`). No install on the A51 without a data backup and the owner's OK.
- Gates: web `bash $SP/webgate.sh` (WEB GATE OK, 24 warnings); Android `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug` (Java 25, portable SDK per memory).

## Review Focus

1. Session expired while the app was in the background: the first play call gets 401 — refresh once, retry, no error shown (Task 3 test `playRefreshesOnceOn401`).
2. Signed out, or social backend not configured: no Brainshelf row in More, no crash (Task 5 test `moreHasNoBrainshelfWithoutSocial`).
3. Player without a community profile: Today and stats work, Board shows the hint, tapping it opens Account (Task 4 test `profilelessPlayerSeesHint`).
4. Offline on Today: error banner with Try again, not a blank screen (ported `TodayViewModelTest` error case, Task 4).
5. Dark looks (Classic dark, Night, Ink): kind colours and quote card readable (Task 6 screenshots).

---

### Task 1: Website ships the Bridge word lists (own branch `fix/brainshelf-words`, off `main`)

**Files:**
- Create: `web/scripts/copy-brainshelf-words.mjs`, `web/scripts/copy-brainshelf-words.test.ts`
- Modify: `web/package.json` (`predev`, `prebuild`), `.gitignore` (`web/public/words/`)

- [ ] **Step 1:** Test `copiesBothWordLists`: running the script into a temp dir yields `words.txt` and `common-words.txt` byte-equal to `tools/brainshelf/data/bridge/words.txt` and `tools/brainshelf/data/common-words.txt`. Run `npx vitest run scripts/copy-brainshelf-words.test.ts` — fail.
- [ ] **Step 2:** Script exports `copyWords(repoRoot: string, outDir: string): void`; run as main copies into `web/public/words`. Hook as `predev`/`prebuild` (chain with any existing pre-script). Rerun — pass. `npm run build` then `ls dist/words` shows both files. Web gate green.
- [ ] **Step 3:** Commit; ask owner OK → push, PR, merge; after Pages deploy `curl --ssl-no-revoke -s -o /dev/null -w "%{http_code}" https://marioruidacosta.github.io/MyBooksNewGeneration/app/words/words.txt` → `200`. Then back to `feature/brainshelf-android`, merge `main`.

### Task 2: Game logic and models in shared

**Files:**
- Create under `shared/src/commonMain/kotlin/com/mcosta/mybooks/brainshelf/`: `Play.kt` (from `core/model/Play.kt`), `GameError.kt`, `Kind` (inside `Play.kt` as in the source), `game/BridgeDraft.kt`, `game/Days.kt`, `game/GlyphGeometry.kt`, `game/ShelfDraft.kt`, `game/WordIndex.kt`, `game/BookSearch.kt`
- Tests under `shared/src/commonTest/kotlin/com/mcosta/mybooks/brainshelf/`: ported `PlayJsonTest`, `BridgeDraftTest`, `DaysTest`, `GlyphGeometryTest`, `ShelfDraftTest`, `WordIndexTest`, `BookSearchTest`

**Interfaces:**
- Produces: `DayView`, `PuzzleView`, `AttemptView`, `ActionResult`, `Kind`, `GameError` (same names and JSON as the source); `BoardRow(rank: Int, userId: String, username: String, displayName: String, avatarUrl: String?, score: Int, streak: Int, isMe: Boolean)`; `MyStats(todayScore: Int?, total: Int, currentStreak: Int, bestStreak: Int, todayRank: Int?, allTimeRank: Int?)`.

- [ ] **Step 1:** Port the tests (package renamed; `BoardRow` cases use the new fields). Run `./gradlew :shared:testAndroidHostTest --tests "com.mcosta.mybooks.brainshelf.*"` — fail (no sources).
- [ ] **Step 2:** Port the sources; java.time/java.text → kotlinx-datetime and plain Kotlin. Rerun — pass. **Commit.**

### Task 3: `BrainshelfApi` on Libravio's Supabase client

**Files:**
- Create: `shared/src/commonMain/kotlin/com/mcosta/mybooks/brainshelf/BrainshelfApi.kt`, `.../brainshelf/SupabaseBrainshelf.kt`
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/social/Services.kt` (`SocialServices` gets `val brainshelf: BrainshelfApi? = null`), `.../social/supabase/SupabaseSocial.kt` (builds it)
- Test: `shared/src/androidHostTest/kotlin/com/mcosta/mybooks/brainshelf/SupabaseBrainshelfTest.kt` (Ktor `MockEngine`, as the old `HttpPlayApiTest`/`SupabaseAccountTest`)

**Interfaces:**
- Produces: `interface BrainshelfApi` = the old `PlayApi` methods (unchanged signatures) plus `suspend fun boardToday(limit: Int = 50): List<BoardRow>`, `suspend fun boardAllTime(limit: Int = 50): List<BoardRow>`, `suspend fun myStats(): MyStats?`.

- [ ] **Step 1:** Tests, each failing first:
  - `playPostsToBrainshelfPlayWithTheSessionToken`: request URL ends `/functions/v1/brainshelf-play`, header `Authorization: Bearer <access token>`, body `{"action":"today"}` (action names as in the old `HttpPlayApi`).
  - `playRefreshesOnceOn401`: first reply 401, second 200 → one refresh, result returned; two 401s → `GameError` auth.
  - `boardCallsTheRpcAndBuildsAvatarUrls`: `rpc/brainshelf_board_today` with `{"p_limit":50}`; row `avatar_path "u1/a.jpg"` → `avatarUrl` `<url>/storage/v1/object/public/avatars/u1/a.jpg`, null stays null.
  - `myStatsMapsTheRow`.
- [ ] **Step 2:** Implement with the old `HttpPlayApi` error mapping; token from `client.auth.currentAccessTokenOrNull()`, refresh via `client.auth.refreshCurrentSession()`; RPCs via `client.postgrest.rpc`. Rerun — pass. **Commit.**

### Task 4: Screens and view models

**Files:**
- Create under `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/brainshelf/`: `today/` (TodayScreen, TodayCards, TodayViewModel, PracticeScreen, ShareText), `rule/`, `glyph/`, `bridge/`, `firstline/`, `shelf/` (Screen + ViewModel each), `board/` (BoardScreen, BoardViewModel, BoardLayout), `about/AboutScreen.kt`, `common/` (BackHeader, Countdown, ErrorBanner, GlyphView, KindStyle, Motion, PracticeBanner, PuzzleChrome, Weekday), `BrainshelfHome.kt` (Today · Board · About tabs), `WordLists.kt` (`fun interface WordLists { suspend fun load(): WordIndex }`)
- Tests: ported view-model and layout tests (`TodayViewModelTest`, `RuleViewModelTest`, `GlyphViewModelTest`, `BridgeViewModelTest`, `FirstLineViewModelTest`, `ShelfViewModelTest`, `BoardViewModelTest`, `BoardLayoutTest`, `ShareTextTest`, `TodaySummaryTest`, `MotionTest`) in `shared/src/commonTest/.../ui/brainshelf/`; Compose tests (`TodayScreenTest`, `AboutScreenTest`, `PuzzleChromeTest`, new `BoardScreenTest`) in `androidApp/src/test/kotlin/com/mcosta/mybooks/brainshelf/`

**Interfaces:**
- Consumes: Task 2 models, Task 3 `BrainshelfApi`.
- Produces: `@Composable fun BrainshelfHome(api: BrainshelfApi, words: WordLists, hasProfile: Boolean?, onOpenAccount: () -> Unit, onBack: () -> Unit)`; `KindStyle` colours derived from `MaterialTheme.colorScheme` (hues: rule #1f9a92, glyph #8e55a0, bridge #c97a14, first line #4a6fc4, shelf #6a8f24, mixed as on the web).

- [ ] **Step 1:** Port tests; drop profile/photo/report/block/sign-in cases; `ShareTextTest` expects the Global Constraints link; add `profilelessPlayerSeesHint` (`hasProfile = false` → text `Make a community profile to appear on the board`, click calls `onOpenAccount`) and `boardShowsAtUsernames` (`@ana`). Run both gate test tasks — fail.
- [ ] **Step 2:** Port screens/view models; board pictures via Libravio's existing avatar composable; old theme/Color/Type files not ported. Rerun — pass. **Commit.**

### Task 5: Entry in More, navigation, word assets

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/settings/MoreScreen.kt` (`onOpenBrainshelf: (() -> Unit)? = null`, row after Quotes), `.../ui/MyBooksNavHost.kt` (`Routes.BRAINSHELF = "brainshelf"`), `shared/src/commonMain/kotlin/com/mcosta/mybooks/AppContainer.kt` (`brainshelfWords: WordLists?`), `androidApp/build.gradle.kts` (copy the two word files into generated assets, as the old `CopyWordAssets`), Android container wiring
- Test: `androidApp/src/test/kotlin/com/mcosta/mybooks/HomeAndMoreUiTest.kt`

- [ ] **Step 1:** Tests: `moreListsBrainshelfAfterQuotes` (rows in order Notifications?, Physical library, Book news, Quotes, Brainshelf, Settings), `moreHasNoBrainshelfWithoutSocial`, `brainshelfRowOpensToday`; asset test `wordAssetsArePackaged` (both files readable from assets). Run — fail.
- [ ] **Step 2:** Implement; Back from Brainshelf returns to More. Rerun — pass; all Android gates green. **Commit.**

### Task 6: Screenshots and install

- [ ] **Step 1:** `BrainshelfScreenshotTest` (pattern of `NewsScreenshotTest`, output `build/screenshots/brainshelf`): Today, each puzzle, Board, About in every `Look`; fix contrast found. **Commit.**
- [ ] **Step 2:** Show the shots to the owner. With their OK: back up the app data on the A51 (as earlier installs), install debug build, verify book counts unchanged, owner plays a puzzle.

## Finish

Final whole-branch review (self-review unless the owner asks for a subagent); owner OK → push, PR, merge.
