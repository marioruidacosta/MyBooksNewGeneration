# Brainshelf arcade, Books Quiz and look setting (Android) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Port the website's Brainshelf arcade and Books Quiz to the Android app, with the "Brainshelf look" setting (Arcade, or Follow app theme) built in from the start.

**Architecture:**
- Model and API first: Books Quiz, wire-compatible with the live `brainshelf-play` function.
- Then pure arcade rules (stars, pot, lives, chips), mirroring the website's `core/pot.ts`, `core/progress.ts` and `screens/today/chips.ts`.
- Then one `BrainshelfPalette`, provided through a CompositionLocal, with two builders (fixed Arcade, and from the current Material `ColorScheme`). Every Brainshelf composable reads colours only from it, so the two looks cannot drift apart.
- Then the shared arcade components, the screens restyled onto them, the quiz screen, and screenshots of both looks.

**Tech Stack:** Kotlin Multiplatform with Compose Multiplatform (`shared/`), AndroidX ViewModel and Navigation, kotlinx.serialization, JUnit + Robolectric + compose-ui-test (`androidApp/src/test`), host tests (`shared/src/androidHostTest`).

**Spec:**
- `docs/superpowers/specs/2026-12-20-brainshelf-look-setting-and-android-design.md`: Android delivery, setting, Follow look, testing.
- It builds on `docs/superpowers/specs/2026-12-20-brainshelf-arcade-and-quiz-design.md`: Part 1, the arcade look; Part 2, Books Quiz rules and screen; Knock-on changes.
- The live website (`web/src/brainshelf/`, PR #134, #135) is the reference for behaviour and copy.

## Global Constraints

- **Gradle.** Run from the repo root: `G="./gradlew --max-workers=1 -Dorg.gradle.jvmargs=-Xmx2g -Pkotlin.compiler.execution.strategy=in-process"`. Unit tests use `$G :androidApp:testDebugUnitTest --tests '<class>'`; host tests use `$G :shared:testAndroidHostTest --tests '<class>'`.
- **Setting.**
  - Label "Brainshelf look". Choices "Arcade" (description "Always dark") and "Follow app theme". Default Arcade.
  - Stored in `Appearance` prefs under key `brainshelf_look`, values `ARCADE` and `THEME`; missing or unknown means Arcade.
  - Takes effect at once. It sits in Settings, Appearance, right under the Theme choices.
- **Game colours.**
  - Secret Rule `#1fb59a` (deep `#0f5e52`), Glyph `#9b5de5` (`#4b2580`), Bridge `#ff9f1c` (`#7a3410`), First Line `#4f8cff` (`#1b3a8a`), Shelf Order `#43aa8b` (`#12553f`), Books Quiz `#f15bb5` (`#7a1650`).
  - Right `#1fb59a`, wrong `#e5484d`. Dark ink on game colours `#1a1033`.
  - Arcade background `#17123a` → `#3b2a8f` radial; arcade gold `#ffd23f`.
- **Follow look.**
  - Tiles are solid game-colour gradients with text `#1a1033`, a light icon square, and a 3D shadow in a darker shade of the game colour.
  - Page, cards, text, accent and gold come from the look's Material colour scheme.
  - Every text pair passes WCAG AA (4.5:1) in all 9 looks, including `WALLPAPER`, in light and dark.
- **Quiz.**
  - 20 s per question. The clock resumes from the server's `secondsLeft`. Score 20 per right answer, 10 with 50:50.
  - TalkBack hears "10 seconds left" and "5 seconds left".
  - Never "failed": the attempt is `solved` when all are answered or timed out.
- **Copy, verbatim from the website:**
  - "Continue: <game>", "Continue · N of 5 done", "Play", "Continue · N left" (Glyph).
  - "I know the rule →", "N-day streak", "Today S / M · D of N done".
  - "+S", "Next: <game>", "Back to board", "Hint used", "No hint", "Out of tries", "You gave up", "N of M right".
  - "N of T free tests left" / "tries left" / "guesses left", "P points possible".
  - "Start", "Next", "Time's up", "Right!", "Not quite", "N in a row", "Answer: X", "Your answers".
- **Behaviour mirrored from the PR #134 review fixes:**
  - Next after "Time's up" moves on.
  - Confetti only when the game ends in this visit.
  - The quiz tile reads "Continue · N of 5 done".
  - Secret Rule says "I know the rule →".
  - A finished quiz with no explanation yet lists your answers.
- **General.**
  - Reduce motion (`LocalReduceMotion`) turns off pulse, shine, pop, shake, confetti and float.
  - Touch targets are at least 48 dp. At 360 dp width, nothing is clipped.
  - LF line endings. No new dependencies.

## Review Focus

1. **Quiz reopened mid-question** (the app was killed, or reopened after 15 s): the clock shows the server's `secondsLeft`, not 20. Reopened after 25 s: the next request returns the question timed out, and the screen shows "Time's up" with Next. Tests in Task 6.
2. **An older five-game day** (Practice before Books Quiz): it shows 5 tiles, max 500, and share text with 5 marks; nothing waits on a missing quiz. Tests in Tasks 1 and 2.
3. **Dynamic wallpaper colours** (`WALLPAPER`) in the Follow look: every text pair still passes AA, because text colour is chosen by contrast and not assumed. Test in Task 3.
4. **Rotation or process death mid-game**: the look and game state survive. Draft state already lives in `SavedStateHandle`. The quiz keeps no client-only state that matters, since everything reloads from the server. Test in Task 6.
5. **Changing the look while a game is open**: colours swap and the game keeps its state, because the palette is read through a CompositionLocal and not by restarting the screen. Test in Task 3.

---

### Task 1: Books Quiz model and API

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/brainshelf/Play.kt`
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/brainshelf/PlayApi.kt`
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/brainshelf/HttpPlayApi.kt`
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/brainshelf/SupabaseBrainshelf.kt`, if it delegates explicitly.
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/brainshelf/common/KindStyle.kt`. Add `BOOKS_QUIZ` to every `when`: wire `books_quiz`, title "Books Quiz", hint "Five quick questions about books, 20 seconds each", and an icon. The icon is a circled "?" vector built like `QuoteIcon`.
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/brainshelf/today/ShareText.kt`. Books Quiz is optional: older days share 5 marks.
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/brainshelf/BrainshelfHome.kt`. Route `Kind.BOOKS_QUIZ -> Unit` until Task 6.
- Modify: the test fakes that implement `PlayApi`: `androidApp/src/test/.../today/TodayFakes.kt` (`FakePlay`) and `shared/src/commonTest/.../SupabaseBrainshelfTest.kt`.
- Test: `shared/src/androidHostTest/kotlin/com/mcosta/mybooks/brainshelf/PlayJsonTest.kt`, `HttpPlayApiTest.kt`
- Test: `androidApp/src/test/kotlin/com/mcosta/mybooks/ui/brainshelf/today/ShareTextTest.kt`

**Interfaces:**
- Produces, in `Play.kt`:
  - `Kind.BOOKS_QUIZ` (`@SerialName("books_quiz")`).
  - `@Serializable data class BooksQuizPublic(val count: Int, val kinds: List<String>)`.
  - `@Serializable data class QuizAnswered(val prompt: String, val choices: List<String>, val choice: Int?, val answer: Int, val correct: Boolean, val timedOut: Boolean, val hinted: Boolean, val fact: String)`.
  - `@Serializable data class QuizCurrent(val index: Int, val prompt: String, val choices: List<String>, val secondsLeft: Int, val removed: List<Int>)`.
  - `@Serializable data class QuizProgress(val answered: List<QuizAnswered>, val current: QuizCurrent?)`.
  - `@Serializable data class QuizSolution(val prompt: String, val choices: List<String>, val answer: Int, val fact: String)`.
  - `AttemptView.quiz: QuizProgress? = null`.
  - `PuzzleView.BooksQuiz(difficulty, public: BooksQuizPublic, attempt)`.
  - `Explanation.BooksQuiz(val questions: List<QuizSolution>)`, decoded where the other explanations are, on the `kind` tag `books_quiz`.
  - `Verdict.QuizQuestion(val question: QuizCurrent)` and `Verdict.QuizResult(val correct: Boolean, val timedOut: Boolean, val answer: Int, val fact: String)`.
- Produces, in `PlayApi`: `suspend fun quizNext(date: String): ActionResult` and `suspend fun quizAnswer(date: String, index: Int, choice: Int): ActionResult`.
  - Wire actions `quiz_next {date}` and `quiz_answer {date, index, choice}`.
  - `PlayJson.action` maps `quiz_next` → `QuizQuestion(v.question)` and `quiz_answer` → `QuizResult`.
  - The 50:50 is the existing `hint(date, Kind.BOOKS_QUIZ)`.

- [ ] **Step 1: Write the failing tests**
  - `PlayJsonTest`:
    - `aBooksQuizDayDecodes`: a day with a `books_quiz` puzzle whose attempt has `quiz.answered` (1 item, `choice: null`, `timedOut: true`) and `quiz.current` (`secondsLeft: 14`, `removed: [1, 3]`). Assert the types and values come through.
    - `quizNextAndQuizAnswerVerdicts`: `PlayJson.action(text, Kind.BOOKS_QUIZ, "quiz_next")` gives `Verdict.QuizQuestion` with index 2. `"quiz_answer"` gives `QuizResult(correct = false, timedOut = true, answer = 0, fact = "…")`.
    - `aBooksQuizExplanationDecodes`: 5 `QuizSolution`.
  - `HttpPlayApiTest`, `quizRequestsCarryTheirFields`: the body of `quizAnswer("2026-12-20", 2, 3)` has `action = "quiz_answer"`, `index = 2`, `choice = 3`; the body of `quizNext` has `action = "quiz_next"`.
  - `ShareTextTest`:
    - `aSixGameDaySharesSixMarks`: the marks string has length 6, in kind order, quiz last.
    - `aFiveGameDayStillShares`: a day without a quiz gives 5 marks, not null.
    - `aPlayingQuizHoldsTheShareBack`: null.

- [ ] **Step 2: Run them and watch them fail**

Run: `$G :shared:testAndroidHostTest --tests '*PlayJsonTest' --tests '*HttpPlayApiTest'`, then `$G :androidApp:testDebugUnitTest --tests '*ShareTextTest'`.
Expected: compile failure on `BOOKS_QUIZ`, `quizNext` and `QuizCurrent`.

- [ ] **Step 3: Implement** the interfaces above.
  - `shareText`: use the kinds in order. `BOOKS_QUIZ` counts only when the day has it, as `OPTIONAL` does in `web/src/brainshelf/core/shareText.ts`. Score is the sum of all puzzles.
  - Fix every exhaustive `when` that the compiler flags.

- [ ] **Step 4: Run the same commands.** Expected: PASS. Then run the full suites: `$G :shared:testAndroidHostTest :androidApp:testDebugUnitTest`. Expected: BUILD SUCCESSFUL.

- [ ] **Step 5: Commit.** `git commit -m "Brainshelf Android: Books Quiz model and API"`

### Task 2: Arcade rules (pure)

**Files:**
- Create: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/brainshelf/arcade/ArcadeRules.kt`
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/brainshelf/today/TodayCards.kt`. Delete `puzzleChip`/`PuzzleChip`/`ChipState` once Task 5 no longer uses them; until then, keep them.
- Test: `androidApp/src/test/kotlin/com/mcosta/mybooks/ui/brainshelf/arcade/ArcadeRulesTest.kt`

**Interfaces:** all produced here and used by Tasks 4 to 7.
- `fun starsFor(score: Int): Int`
- `fun potFor(p: PuzzleView): Int`
- `data class Lives(val left: Int, val total: Int, val label: String)` and `fun livesFor(p: PuzzleView): Lives?`
- `fun dayMax(day: DayView): Int`, which is `100 * puzzles.size`
- `fun nextToPlay(day: DayView): Kind?`
- `fun finishDetail(a: AttemptView): String`
- `fun tileStatus(p: PuzzleView, isNext: Boolean): String`
- `fun chipLabel(p: PuzzleView): String`
- Constants mirror `web/src/brainshelf/core/pot.ts`: hint factor 0.7, 3 free tests, 5 Glyph tries, 6 guesses, 4 shelf tries, quiz 20/10.
- `tileStatus`, as `web/src/brainshelf/screens/today/DayCards.tsx` does it:
  - "S pts" when finished;
  - the `chipLabel` when started;
  - "Play next" when `isNext`;
  - otherwise "Difficulty d/7".

- [ ] **Step 1: Write the failing tests.** The numbers come from `web/src/brainshelf/core/pot.test.ts`.
  - `starsFor(90) == 3`, `starsFor(60) == 2`, `starsFor(1) == 1`, `starsFor(0) == 0`.
  - Pot:
    - Secret Rule with 5 tests and a hint: `round(0.7 * 90) == 63`.
    - Glyph with 2 wrong tries: 60.
    - First Line with 2 guesses: 70.
    - Shelf Order with 1 try: 80.
    - Quiz with 2 right answers (one hinted) and the current question 50:50'd: `20 + 10 + 10 + 2*20 == 80`.
    - A finished game keeps its score.
  - `livesFor`: Secret Rule with 1 test gives `Lives(2, 3, "2 of 3 free tests left")`; Bridge and Books Quiz give null.
  - `dayMax` is 500 for a 5-puzzle day and 600 for 6.
  - `nextToPlay` returns the first playing game in kind order, and null when all are done.
  - `finishDetail`:
    - quiz with 3 of 5 right: "3 of 5 right";
    - failed: "Out of tries";
    - gave up: "You gave up";
    - hinted: "Hint used";
    - else "No hint".
  - `chipLabel`:
    - a quiz with 2 answered: "Continue · 2 of 5 done";
    - a quiz not started: "Play";
    - Glyph with 2 wrong: "Continue · 3 left".

- [ ] **Step 2: Run and watch it fail.** Run: `$G :androidApp:testDebugUnitTest --tests '*ArcadeRulesTest'`. Expected: unresolved references.
- [ ] **Step 3: Implement** `ArcadeRules.kt`.
- [ ] **Step 4: Run.** Expected: PASS.
- [ ] **Step 5: Commit.** `git commit -m "Brainshelf Android: arcade rules (stars, pot, lives, chips)"`

### Task 3: Look setting and palette

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/data/Appearance.kt`. Add `enum class BrainshelfLook { ARCADE, THEME }`, `val brainshelfLook: StateFlow<BrainshelfLook>` and `fun setBrainshelfLook(look: BrainshelfLook)`, with key `brainshelf_look`.
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/settings/SettingsViewModel.kt` and `SettingsScreen.kt`.
- Create: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/brainshelf/arcade/Palette.kt`
- Modify: `BrainshelfHome.kt`. Add a parameter `look: BrainshelfLook = BrainshelfLook.ARCADE` and wrap the NavHost in `BrainshelfTheme(look)`.
- Modify: `ui/MyBooksNavHost.kt` (line ~755). Collect `appearance.brainshelfLook` and pass it in.
- Test: `shared/src/commonTest/kotlin/com/mcosta/mybooks/data/AppearanceTest.kt` (create it, or extend the existing one; check for one first).
- Test: `androidApp/src/test/kotlin/com/mcosta/mybooks/ui/brainshelf/arcade/PaletteTest.kt`
- Test: `shared/src/commonTest/.../settings/SettingsViewModelTest.kt`

**Interfaces:**
- `@Immutable data class BrainshelfPalette`, with these fields:
  - `page: Color`, `glow: Color` (the top of the page's radial), `surface: Color`, `surfaceStrong: Color`, `line: Color`, `lineStrong: Color`;
  - `ink: Color`, `inkSoft: Color`, `accent: Color`, `onAccent: Color`;
  - `goldInk: Color`, `goldFill: Color`, `onGold: Color`, `goldDeep: Color`;
  - `error: Color`, `solidTiles: Boolean`, `tileInk: Color`, `dark: Boolean`.
- `val ArcadePalette: BrainshelfPalette`:
  - page `#17123a`, glow `#3b2a8f`, surface white 8% over page, surfaceStrong white 12%, line white 14%, lineStrong white 25%;
  - ink white, inkSoft white 74%, accent and gold `#ffd23f`, onAccent and onGold `#1a1033`, goldDeep `#b8890b`;
  - error `#ff8a8f`, `solidTiles = false`, tileInk white, `dark = true`.
- `fun themedPalette(scheme: ColorScheme, dark: Boolean): BrainshelfPalette`:
  - page `background`, glow `primary` at 12% over background, surface `surfaceContainer`, surfaceStrong `surfaceContainerHigh`;
  - line `outlineVariant`, lineStrong `outline`, ink `onSurface`, inkSoft `onSurfaceVariant`, accent `primary`, onAccent `onPrimary`;
  - goldInk `tertiary`, goldFill `tertiaryContainer`, onGold `onTertiaryContainer`, goldDeep `tertiary` darkened 40%;
  - error `error`, `solidTiles = true`, tileInk `#1a1033`.
  - Then **every text pair goes through `readable(fg, bg)`**.
- `fun contrast(a: Color, b: Color): Double` (WCAG).
- `fun readable(fg: Color, bg: Color, min: Double = 4.5): Color` returns `fg` when it passes. Otherwise it returns whichever of `#1a1033` and white has the higher contrast.
- `val Kind.game: Color` and `val Kind.deep: Color` (the hex values above). Also `fun BrainshelfPalette.tileTop(kind)` and `tileBottom(kind)`:
  - arcade: `lerp(deep, game, 0.35)` → `deep`;
  - follow: `lerp(game, White, 0.28)` → `lerp(game, White, 0.12)`.
- `val LocalBrainshelfPalette = staticCompositionLocalOf { ArcadePalette }` and `@Composable fun BrainshelfTheme(look: BrainshelfLook, content: @Composable () -> Unit)`.
  - Under ARCADE, it also wraps `MaterialTheme(colorScheme = darkColorScheme(...from ArcadePalette))`, so Material fields and dialogs inside Brainshelf are dark.
  - Under THEME, it uses `themedPalette(MaterialTheme.colorScheme, …)` and leaves MaterialTheme as it is.

- [ ] **Step 1: Write the failing tests**
  - `AppearanceTest`:
    - `brainshelfLookIsArcadeByDefault`;
    - `aChosenBrainshelfLookIsRemembered`: a new `Appearance` over the same prefs reads THEME;
    - `anUnknownStoredLookIsArcade`.
  - `SettingsViewModelTest`, `choosingFollowAppThemeStoresIt`.
  - `PaletteTest` (Robolectric, `@Config(sdk = [34])` for the wallpaper schemes):
    - `everyTextPairPassesAaInEveryLookAndBothModes`. For each `Look` except WALLPAPER, in both `systemDark` modes, use `themedPalette(lookColors(look, dark), …)`. Plus `dynamicLightColorScheme(context)` and `dynamicDarkColorScheme(context)` for WALLPAPER, plus `ArcadePalette`.
      - Pairs at ≥ 4.5: ink/page, ink/surface, inkSoft/surface, ink/surfaceStrong, onAccent/accent, onGold/goldFill, goldInk/page, goldInk/surface, error/page.
      - In Follow, also `tileInk` on `tileBottom(kind)` and on `tileTop(kind)` for all 6 kinds.
    - `readablePicksTheBetterInkWhenTheWishFails`: `readable(White, Color(0xFFFFD23F))` is `#1a1033`.
  - Compose test `changingTheLookKeepsTheScreensState`:
    - set content `BrainshelfTheme(look)` around a `rememberSaveable` counter;
    - switch `look` from ARCADE to THEME;
    - the counter keeps its value and `LocalBrainshelfPalette.current.solidTiles` flips.
  - Compose test `settingsShowsBrainshelfLookUnderTheme`: "Brainshelf look", "Arcade", "Always dark" and "Follow app theme" are shown; clicking "Follow app theme" calls `setBrainshelfLook(THEME)`.

- [ ] **Step 2: Run and watch them fail.** Run: `$G :shared:testAndroidHostTest :androidApp:testDebugUnitTest --tests '*AppearanceTest' --tests '*PaletteTest' --tests '*SettingsViewModelTest'`. Expected: unresolved references.
- [ ] **Step 3: Implement.**
  - The setting UI copies the Theme radio rows: `selectableGroup`, 48 dp rows, `Role.RadioButton`.
  - "Always dark" is a `bodySmall` line under "Arcade".
- [ ] **Step 4: Run.** Expected: PASS. If a pair fails for a look, fix it through `readable` or the builder's choice of scheme role; never by lowering 4.5.
- [ ] **Step 5: Commit.** `git commit -m "Brainshelf Android: look setting and palette"`

### Task 4: Arcade components

**Files:**
- Create: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/brainshelf/arcade/GameFrame.kt`
- Create: `arcade/Arcade3D.kt`: `Button3D`, `PowerUp`, `Tile`, `Pill`.
- Create: `arcade/Finish.kt`: `Stars`, `PointsBar`, `FinishScreen`, `Confetti`.
- Create: `arcade/ArcadeDay.kt`: `ArcadeDayViewModel`.
- Modify: `common/Motion.kt`, only to add `rememberInfinite(…)` for pulse and shine. It returns a constant under reduce motion.
- Test: `androidApp/src/test/kotlin/com/mcosta/mybooks/ui/brainshelf/arcade/GameFrameTest.kt`, `FinishScreenTest.kt`, `ArcadeDayViewModelTest.kt`

**Interfaces:**
- Consumes: Task 2 rules and Task 3 `LocalBrainshelfPalette`.
- `@Composable fun GameFrame(kind: Kind, lives: Lives?, pot: Int, onBack: () -> Unit, modifier: Modifier = Modifier, topRight: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit)`
  - The top row has a "‹ Back" text button, then lives, then the pot.
  - Lives are life emoji per kind: 🧪 ❤️ 🔗 📖 📚 ❓. Lost lives show at 25% alpha. The row's `contentDescription` is `lives.label`.
  - The pot shows "⭐ P" with `contentDescription` "P points possible".
  - `topRight` replaces lives and pot; the quiz uses it for its timer.
  - Below the top row comes the badge: the icon in a 34 dp square of `kind.game`, plus the title. The background is a radial `kind.deep` glow in Arcade, `kind.game` at 14% in Follow.
- `@Composable fun Button3D(text: String, onClick: () -> Unit, color: Color, ink: Color, modifier: Modifier = Modifier, enabled: Boolean = true, leading: String? = null)`
  - A 5 dp bottom shadow, pressed offset 3 dp, minimum height 48 dp.
- `@Composable fun PowerUp(label: String, onClick: () -> Unit, enabled: Boolean)`, drawn in `goldFill`/`onGold`.
- `@Composable fun FinishScreen(kind: Kind, score: Int, detail: String, label: String, dayScore: Int, dayMax: Int, next: Kind?, onNext: () -> Unit, onBoard: () -> Unit, celebrate: Boolean)`
  - "+S", `starsFor(score)` stars, the detail, a `PointsBar` captioned "label S / M".
  - "▶ Next: <game>" when `next != null`, and "Back to board".
  - Confetti (testTag `confetti`) only when `celebrate` is true and motion is on.
- `class ArcadeDayViewModel(play: PlayApi, val date: String) : ViewModel()`
  - `val day: StateFlow<DayView?>`, and `fun apply(kind: Kind, attempt: AttemptView)`, which replaces that puzzle's attempt in `day`.
  - `fun finishInfo(practice: Boolean): FinishInfo?`, with `data class FinishInfo(val dayScore: Int, val dayMax: Int, val label: String, val next: Kind?)`. The label is "Practice" or "Today".
- `data class ArcadeNav(val day: ArcadeDayViewModel, val onNext: (Kind) -> Unit, val onBoard: () -> Unit)` and `val LocalArcadeDay = staticCompositionLocalOf<ArcadeNav?> { null }`. `BrainshelfHome` provides it per puzzle route from Task 6 on: `onNext` navigates to `puzzleRoute(date, next)`, popping the current route; `onBoard` pops back to HOME or PRACTICE. Screens read it; with null (tests, previews) the finish shows no Next and Back to board does nothing.

- [ ] **Step 1: Write the failing tests**
  - `GameFrameTest`:
    - `livesAndPotHaveTextForTalkBack`: nodes with contentDescription "2 of 3 free tests left" and "95 points possible";
    - `backCallsOnBack`;
    - `topRightReplacesLivesAndPot`.
  - `FinishScreenTest`:
    - `showsScoreStarsDetailAndButtons`: "+80", "Hint used", "▶ Next: Secret Rule" (or "Next: Secret Rule" with the arrow hidden from accessibility, matching how the button is built), "Back to board";
    - `noNextWhenTheDayIsDone`;
    - `confettiOnlyWhenCelebrating`: the `confetti` node exists only with `celebrate = true`;
    - `noConfettiUnderReduceMotion`.
  - `ArcadeDayViewModelTest`, `applyingAFinishedAttemptMovesNextAndScore`:
    - day: Rule solved 80, Glyph playing, rest playing;
    - after `apply(GLYPH, solved 60)`, `finishInfo(false)` is `FinishInfo(140, 600, "Today", Kind.BRIDGE)`.
- [ ] **Step 2: Run and watch them fail.** Run: `$G :androidApp:testDebugUnitTest --tests '*GameFrameTest' --tests '*FinishScreenTest' --tests '*ArcadeDayViewModelTest'`. Expected: unresolved references.
- [ ] **Step 3: Implement.**
  - Colours come only from `LocalBrainshelfPalette` and `Kind.game`/`deep`.
  - Pills use `surfaceStrong`.
  - The bar fill is a `goldInk` → `accent` → `goldInk` gradient that shines under motion.
- [ ] **Step 4: Run.** Expected: PASS.
- [ ] **Step 5: Commit.** `git commit -m "Brainshelf Android: arcade frame, buttons and finish screen"`

### Task 5: Today, Practice, Board and About in the arcade

**Files:**
- Modify: `ui/brainshelf/today/TodayScreen.kt` and `TodayCards.kt`; delete the old ring, the chip and `PuzzleCard`.
- Modify: `ui/brainshelf/today/PracticeScreen.kt`
- Modify: `ui/brainshelf/board/BoardScreen.kt`
- Modify: `ui/brainshelf/about/AboutScreen.kt`
- Modify: `ui/brainshelf/BrainshelfHome.kt`. The page background is drawn from the palette: `page` plus a radial `glow` at the top.
- Test: `androidApp/src/test/.../today/TodayScreenTest.kt`, `about/AboutScreenTest.kt`, `board/BoardScreenTest.kt`

**Interfaces:**
- Consumes: Tasks 2, 3 and 4.
- Today:
  - The HUD is a pill "🔥 N-day streak" (signed-in only), the short date, and a pill "⭐ S".
  - `PointsBar` is captioned "Today S / M · D of N done".
  - A 2-column grid of tiles in kind order. Each tile shows the icon square, the title, `tileStatus` and stars when finished. The next tile has a 3 dp `accent` outline and pulses.
  - `Button3D` "▶ Continue: <game>" in `accent`/`onAccent`, when `nextToPlay != null`.
  - Then the existing countdown, share button and "Practice past days".
- Practice: each day is a row of 6 (or 5) small squares in game colours, plus its date.
- Board: podium steps 1–3 (gold, silver and bronze tints from the palette), then the rows as tiles; your own row in `accent` 20%.
- About: one panel per game, with the game-colour left edge and badge. The Books Quiz text, verbatim: "Five questions about books: authors, characters, settings, awards and more. Each question gives you 20 seconds, timed by the server, so a reload does not reset it. 50:50 removes two wrong answers and halves that question's points." The credits line reads "Book titles, authors, publication years and quiz facts: Wikidata (CC0)."

- [ ] **Step 1: Write the failing tests**
  - `TodayScreenTest`:
    - `sixTilesInKindOrderWithStatus`: "Secret Rule" "80 pts", "Glyph" "Continue · 3 left", "Books Quiz" "Play next" or "Play" by state;
    - `continueOpensTheNextGame`: clicking "Continue: Glyph" calls `onOpenPuzzle(date, GLYPH)`;
    - `pointsCaption`: "Today 80 / 600 · 1 of 6 done";
    - `anOlderDayShowsFiveTilesAndMax500`.
  - `AboutScreenTest`, `aboutDescribesBooksQuizAndItsTimer`: the text contains "20 seconds" and "50:50".
  - `BoardScreenTest`, `podiumAndRowsShowRankNameAndScore`: keep the existing assertions on names and scores.
- [ ] **Step 2: Run and watch them fail.** Run: `$G :androidApp:testDebugUnitTest --tests '*TodayScreenTest' --tests '*AboutScreenTest' --tests '*BoardScreenTest'`. Expected: FAIL (old texts).
- [ ] **Step 3: Implement.** Update `TodaySummaryTest`/`TodayViewModelTest` only where they asserted removed composables; their state logic stays.
- [ ] **Step 4: Run the full suite.** `$G :androidApp:testDebugUnitTest`. Expected: PASS.
- [ ] **Step 5: Commit.** `git commit -m "Brainshelf Android: Today, Practice, Board and About in the arcade"`

### Task 6: Books Quiz screen

**Files:**
- Create: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/brainshelf/quiz/QuizViewModel.kt`, `QuizScreen.kt`
- Modify: `BrainshelfHome.kt`. Route `Kind.BOOKS_QUIZ -> QuizScreen(viewModel { QuizViewModel(api, date) }, …)`, and provide `LocalArcadeDay` on the puzzle route (Task 4 interface) for every kind.
- Test: `androidApp/src/test/kotlin/com/mcosta/mybooks/ui/brainshelf/quiz/QuizViewModelTest.kt`, `QuizScreenTest.kt`

**Interfaces:**
- Consumes: Task 1 `quizNext`, `quizAnswer`, `hint`; Task 4 `GameFrame`, `FinishScreen`, `ArcadeDayViewModel`, `LocalArcadeDay`; Task 2 `potFor`. The quiz calls `LocalArcadeDay.current?.day?.apply(BOOKS_QUIZ, attempt)` whenever its attempt changes, as `PuzzleChrome` does in Task 7.
- `const val QUIZ_SECONDS = 20`
- `data class QuizUiState`, with these fields:
  - `val view: PuzzleView.BooksQuiz? = null`, `val secondsLeft: Int = 0`, `val timeUp: Boolean = false`;
  - `val last: Verdict.QuizResult? = null`, `val busy: Boolean = false`, `val error: GameError? = null`;
  - `val solvedPulse: Int = 0`, `val wrongPulse: Int = 0`.
  - Derived: `val combo: Int`, the right answers in a row at the end of `answered`. `val canFiftyFifty: Boolean`, true when there is a current question, no removals yet, and not busy.
- `class QuizViewModel(play: PlayApi, val date: String, now: () -> Long = { Clock.System.now().toEpochMilliseconds() }) : ViewModel()`
  - `fun next()` calls `quizNext`. `fun answer(choice: Int)` calls `quizAnswer(current.index, choice)`, sets `last`, and bumps a pulse. `fun fiftyFifty()` calls `hint(date, BOOKS_QUIZ)`. `fun load()`.
  - The clock sets `deadline = now() + secondsLeft * 1000` whenever a `current` arrives, from load or `next`. A ticker coroutine updates `secondsLeft` every 250 ms. At 0 it sets `timeUp = true` and stops; it never calls the server by itself.
  - When `timeUp`, "Next" calls `next()`. The server returns that question timed out, and the next one.
- Screen, as on the web (`web/src/brainshelf/screens/quiz/QuizScreen.tsx`):
  - `GameFrame` with `topRight` = a timer ring (decorative, `clearAndSetSemantics {}`) and the number.
  - 5 step bars: right green, wrong red, current game colour. Their contentDescription is "Question X of 5".
  - The combo line "N in a row" when 2 or more.
  - Start view: "5 questions about books, 20 seconds each. The clock starts when you tap Start." and a `Button3D` "Start".
  - The question panel, then 4 answer buttons with A–D badges; removed ones are disabled and faded.
  - `PowerUp` "💡 50:50 −50%".
  - After an answer: the verdict "Right!", "Time's up" or "Not quite" (politeLive), the fact, and "Next". After a timeout with no answer: "Time's up" and "Next".
  - A hidden live text: "10 seconds left" when 5 < s ≤ 10, "5 seconds left" when 0 < s ≤ 5, else empty.
  - When finished: `FinishScreen` (celebrate only if `solvedPulse > 0`). Then the explanation's 5 solutions if present, else the list "Your answers": prompt, "Answer: X", fact.

- [ ] **Step 1: Write the failing tests.** Use a fake `PlayApi` scripted like `web/src/brainshelf/test-fakes.ts` `fakeQuiz`, `runTest`, and `now = { testScheduler.currentTime }`.
  - `QuizViewModelTest`:
    - `theClockResumesFromTheServersSecondsLeft`: load a day whose current question has `secondsLeft = 14`. State `secondsLeft == 14`; after `advanceTimeBy(4_000)` it is 10.
    - `atZeroItIsTimeUpAndNextMovesOn`: advance 14 s, so `timeUp` is true. `next()` calls `quizNext` once, `timeUp` becomes false, and `secondsLeft` is 20 for the new question.
    - `answeringShowsTheResultAndFact`: `answer(2)` sends index and choice 2; `last.correct` and `last.fact` come from the verdict.
    - `fiftyFiftyRemovesTwoAndOnlyOnce`: after `fiftyFifty()`, `removed.size == 2` and `canFiftyFifty` is false.
    - `comboCountsRightAnswersInARow`: answered right, wrong, right, right gives combo 2.
    - `aFinishedQuizBumpsSolvedPulseOnlyWhenItEndsHere`: loading an already solved quiz gives `solvedPulse == 0`; answering the fifth question gives 1.
    - `rotationReloadsFromTheServer`: a new VM over the same fake shows the same question and `secondsLeft` from the server.
  - `QuizScreenTest`:
    - `startShowsTheFirstQuestion`;
    - `answersHaveLettersAndRemovedOnesAreDisabled`;
    - `talkBackHearsTenAndFiveSeconds`: the node `quiz-time-status` reads "10 seconds left" at 10 and "5 seconds left" at 5;
    - `finishedWithoutExplanationListsYourAnswers`: "Your answers" and "Answer: …".
- [ ] **Step 2: Run and watch them fail.** Run: `$G :androidApp:testDebugUnitTest --tests '*Quiz*'`. Expected: unresolved references.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run.** Expected: PASS.
- [ ] **Step 5: Commit.** `git commit -m "Brainshelf Android: Books Quiz screen"`

### Task 7: The five games in the frame

**Files:**
- Modify: `ui/brainshelf/common/PuzzleChrome.kt`. It now renders inside `GameFrame`, with new parameters `lives: Lives?`, `pot: Int`, `power: (@Composable () -> Unit)?` and `onBack`. The finish shows `FinishScreen` from `ArcadeDayViewModel` (read from `LocalArcadeDay`, Task 4; provided since Task 6), then `ResultPanel`'s explanation.
- Modify: `rule/RuleScreen.kt`, `glyph/GlyphScreen.kt`, `bridge/BridgeScreen.kt`, `firstline/FirstLineScreen.kt`, `shelf/ShelfScreen.kt`. Restyle each as in "Per game, as mocked up" (arcade spec), with palette colours only.
- Test: `androidApp/src/test/kotlin/com/mcosta/mybooks/ui/brainshelf/rule/PuzzleChromeTest.kt` (extend it).
- Test: one compose test per game file, in the existing test folders: `RuleScreenTest`, `GlyphScreenTest`, `BridgeScreenTest`, `FirstLineScreenTest`, `ShelfScreenTest` (create those missing).

**Interfaces:**
- Consumes: Tasks 2 and 4. The VMs' existing `solvedPulse`/`wrongPulse` drive pop/shake, confetti and haptics.
- Per game:
  - Secret Rule: example and test chips, green ✓ or red ✗; the button reads "I know the rule →" (arrow hidden from TalkBack).
  - Glyph: white word tiles, used ones faded to 45%, dashed answer slots.
  - Bridge: a vertical chain; the open gap is a dashed circle that pulses; "N links left for full points".
  - First Line: the quote on a shining `#4f8cff` card. In Follow, the text is `#1a1033` and the card uses the follow tile gradient. Clue chips use `goldFill`, and "Not these" are struck through.
  - Shelf Order: spines with a 10 dp game-colour left edge. The dragged one rotates −2° and scales 1.03. Right ones turn green with 🔒.
- `PuzzleChrome` keeps the existing give-up dialog and the `ON_RESUME` reload.

- [ ] **Step 1: Write the failing tests**
  - `PuzzleChromeTest`:
    - `playingShowsLivesPotAndPowerUp`;
    - `finishedShowsTheFinishScreenWithNext`: "Next: Glyph" calls `onNext`;
    - `reopeningAFinishedGameHasNoConfetti`.
  - `RuleScreenTest`, `theRuleButtonReadsIKnowTheRule`.
  - One test per other game, asserting its one distinctive piece:
    - Glyph: a used word is disabled;
    - Bridge: "2 links left for full points";
    - First Line: a wrong guess appears struck through under "Not these";
    - Shelf: a right position has contentDescription containing "locked".
- [ ] **Step 2: Run and watch them fail.** Run: `$G :androidApp:testDebugUnitTest --tests '*PuzzleChromeTest' --tests '*ScreenTest'`. Expected: FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run the full suites.** `$G :shared:testAndroidHostTest :androidApp:testDebugUnitTest`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 5: Commit.** `git commit -m "Brainshelf Android: the five games in the arcade frame"`

### Task 8: Screenshots, lint, phone

**Files:**
- Modify: `androidApp/src/test/kotlin/com/mcosta/mybooks/BrainshelfScreenshotTest.kt`
  - Add the quiz screen (question open, `secondsLeft = 14`, one answered) and a finish screen to `screens`.
  - Add the parameter `brainshelfLook`. Shoot every look in THEME, plus Arcade under PAPER and NIGHT. Files go to `build/screenshots/brainshelf/<look>-<brainshelfLook>-<screen>.png`.
  - Also shoot at 360 dp width (`@Config(qualifiers = "w360dp-h800dp")`).

- [ ] **Step 1: Run the screenshots.** `$G :androidApp:testDebugUnitTest --tests '*BrainshelfScreenshotTest'`. Expected: PASS, with PNGs written.
- [ ] **Step 2: Look at them.**
  - Today, a game, the quiz and the finish screen: in NIGHT, PAPER, SEPIA and INK in THEME, and in PAPER in ARCADE, at 360 dp.
  - Expected: nothing clipped, tiles solid in THEME, text readable.
  - Show the owner one light and one dark look.
- [ ] **Step 3: Gate.** `$G :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug`. Expected: BUILD SUCCESSFUL, no new lint errors.
- [ ] **Step 4: Phone, only with the owner's OK.**
  - Back up first: `adb -s R5CN701GNWE exec-out run-as com.mcosta.mybooks.ng tar cf - databases > ~/.mybooks-backups/<stamp>-before-brainshelf-arcade/databases.tar`.
  - Then `$G :androidApp:installDebug`.
  - Open Brainshelf in both looks.
- [ ] **Step 5: Commit any screenshot-test change.** `git commit -m "Brainshelf Android: screenshots in both looks"`
