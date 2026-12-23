# Archived Challenges Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Finished challenges leave the Challenges list and the reading activity carousel, and an "Archived (n)" button beside "New challenge" shows them, on Android and the website.

**Architecture:** "Archived" is a pure function of a challenge's dates and today, defined once per platform next to the existing challenge helpers. The carousel builders drop archived challenges; the Challenges screens split their list into current and archived, and show the archived list behind a toggle button.

**Tech Stack:** Kotlin Multiplatform + Compose (`shared/`), Robolectric UI tests (`androidApp/src/test`), React + TypeScript + Vitest (`web/`).

**Spec:** `docs/superpowers/specs/2026-12-23-challenge-archive-design.md`

## Global Constraints

- Year challenge for year Y is archived when `Y < today.year`. Challenge with dates is archived when `end < today` (the last day itself is still current).
- No stored flag, no sync field, no migration.
- Button text: `Archived (n)`, shown only when n ≥ 1, beside "New challenge"; it toggles a list headed `Archived`, hidden whenever the screen opens.
- Archived list order: newest first by end, a year counting as ending on 31 December; ties: the challenge with dates first.
- The challenge shown at the top of the screen is in neither list.
- The carousel's first card (this year's challenge or the invitation) always stays.
- Gradle: `./gradlew --max-workers=1 -Dorg.gradle.jvmargs=-Xmx2g -Pkotlin.compiler.execution.strategy=in-process <tasks>`; one Gradle at a time, never alongside web checks.

## Review Focus

- 31 December vs 1 January: on 2027-01-01 the 2026 challenge is archived and the carousel starts with the 2027 invitation.
- A challenge with dates on its last day is current; the next day it is archived.
- Opening an archived challenge (from the archive) shows it at the top, and today's year challenge then appears in the main list.
- With only archived challenges, the empty hint shows and the Archived button is there.
- A future year challenge and a not-yet-started challenge with dates stay in the main list.

---

### Task 1: Shared rule, carousel and Challenges state (Kotlin)

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/domain/DatedChallenge.kt`
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/activity/ActivityCards.kt`
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/activity/ReadingActivityViewModel.kt`
- Test: `shared/src/commonTest/kotlin/com/mcosta/mybooks/ui/activity/ActivityCardsTest.kt`, `ReadingActivityViewModelTest.kt`

**Interfaces:**
- Produces: `fun DatedChallenge.isArchived(today: LocalDate): Boolean` (end < today) and `fun isArchivedYear(year: Int, today: LocalDate): Boolean` (year < today.year), both in `DatedChallenge.kt`.
- Produces: `sealed interface ArchivedChallenge { data class Year(val challenge: YearChallenge) ; data class Dated(val progress: DatedProgress) }` in `ReadingActivityViewModel.kt`, and `ReadingActivityState.archived: List<ArchivedChallenge> = emptyList()` in the order above. `others` and `dated` keep only current challenges.

- [ ] **Step 1: Tests.** In `ActivityCardsTest` (today 2026-11-03 as the file uses) change the full-order test's expectation to drop finished challenges with dates and past years, and add `aFinishedChallengeAndPastYearsLeaveTheCarousel` and `onNewYearsDayLastYearsChallengeLeavesAndTheInviteLeads` (today 2027-01-01, goals 2026 → cards `[Invite(2027)]`). In `ReadingActivityViewModelTest` add:
  - `archivedHoldsPastYearsAndFinishedChallengesNewestFirst`: goals 2024, 2025, 2026, 2027; dated E (ends 2026-06-30), F (2025-12-31), L (ends 2026-11-03, today); state `others` = [2027], `dated` = [L], `archived` = [Dated(E), Dated(F), Year(2025), Year(2024)] (F ties 2025's 31 December and comes first).
  - `openingAnArchivedYearShowsItOnTopAndThisYearInTheList`: focus `ActivityFocus.Year(2025)` → `current.year == 2025`, `others` contains 2026, `archived` does not contain 2025.
- [ ] **Step 2: Run, expect FAIL.** `:shared:testAndroidHostTest --tests '*ActivityCardsTest*' --tests '*ReadingActivityViewModelTest*'` → new and changed tests fail.
- [ ] **Step 3: Implement** the two rule functions; in `activityCards` drop the `finished` dated group and the past-years group; in the view model split goals and dated challenges with the rule, build `archived` sorted by `(end date desc, dated before year)`. `HomeViewModel` needs no change (it passes everything to `activityCards`).
- [ ] **Step 4: Run, expect PASS** (same command).
- [ ] **Step 5: Commit** `Archived challenges: rule, carousel and state (shared)`.

### Task 2: Android Challenges screen

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/activity/ReadingActivityScreen.kt`
- Test: `androidApp/src/test/kotlin/com/mcosta/mybooks/ReadingActivityFocusUiTest.kt`; screenshots in `androidApp/src/test/kotlin/com/mcosta/mybooks/ScreenshotTest.kt`

**Interfaces:**
- Consumes: `ReadingActivityState.archived` from Task 1.

- [ ] **Step 1: Tests** in `ReadingActivityFocusUiTest`, with a past year and a finished challenge with dates:
  - `archivedChallengesHideBehindTheirButton`: no node with text `2025 · ` in the list; button `Archived (2)` shown next to `New challenge`; click → heading `Archived` and both rows shown; click again → hidden.
  - `noArchivedButtonWithoutArchivedChallenges`: only this year's goal → no `Archived` button.
  - `anArchivedRowOpensItsChallenge`: open archive, click the 2025 row → `onOpenChallenge(ActivityFocus.Year(2025))`.
- [ ] **Step 2: Run, expect FAIL.** `:androidApp:testDebugUnitTest --tests '*ReadingActivityFocusUiTest*'`.
- [ ] **Step 3: Implement.** Put "New challenge" and an `OutlinedButton("Archived (n)")` in one `Row`; `var showArchived by rememberSaveable { mutableStateOf(false) }` (starts false on each open); when true, a `Heading("Archived")` then rows reusing the existing year and dated row composables (extract them into two private functions so both lists share them).
- [ ] **Step 4: Run, expect PASS**, then add a `challenges-archive` screenshot (archive open) to `ScreenshotTest` for every Look and run it with the Task's tests: `:androidApp:testDebugUnitTest --tests '*ReadingActivityFocusUiTest*' --tests '*ScreenshotTest*'`. Look at every Look's shot.
- [ ] **Step 5: Commit** `Archived challenges on Android`.

### Task 3: Website

**Files:**
- Modify: `web/src/year/datedChallenge.ts`, `web/src/year/activityCards.ts`, `web/src/year/ChallengesPage.tsx`, `web/src/theme.css` (only if the button row needs a gap)
- Test: `web/src/year/activityCards.test.ts`, `web/src/year/ChallengesPage.test.tsx`

**Interfaces:**
- Produces: `export const isArchived = (c: DatedChallenge, today: string): boolean` (`c.end < today`, days as `YYYY-MM-DD` from `dayOf`) and `export const isArchivedYear = (year: number, today: Date): boolean` in `datedChallenge.ts`.

- [ ] **Step 1: Tests.** `activityCards.test.ts`: change `orderIsThisYearFutureOngoingUpcomingFinishedPast` to expect `['2026', '2027', 'B', 'A', 'D', 'C']`; add `onNewYearsDayLastYearsChallengeLeavesAndTheInviteLeads` (today 2027-01-01, goal 2026 → `['invite 2027']`). `ChallengesPage.test.tsx`, same data as Task 1's view-model test:
  - `archivedChallengesHideBehindTheirButton`: list holds 2027 and L only; button `Archived (4)` beside `New challenge`; click → `Archived` heading and rows E, F, 2025, 2024 in that order; click again → gone.
  - `noArchivedButtonWithoutArchivedChallenges`.
  - `openingAnArchivedYearShowsItOnTopAndThisYearInTheList`: focus `{ year: 2025 }` → 2026 in the main list, `Archived (3)`.
- [ ] **Step 2: Run, expect FAIL.** `cd web && npx vitest run src/year`.
- [ ] **Step 3: Implement** the helpers; drop archived from `activityCards`; in `ChallengesPage` split `others`/`listed` into current and archived with the helpers, sort archived per Global Constraints, add `const [showArchived, setShowArchived] = useState(false)`, put both buttons in one row, and render the archived rows with the same markup as the current rows (extract `YearRow` and `DatedRow` components in the file so both lists share them).
- [ ] **Step 4: Run, expect PASS**, then `npx tsc -b` and `npx eslint src/year` (0 errors, no new warnings), and screenshots of the Challenges page (archive closed and open) and the Library carousel in all 8 themes at 390 and 1280 px.
- [ ] **Step 5: Commit** `Archived challenges on the website`.

## Final checks

- `:shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug` — all pass, lint 0.
- `:shared:compileKotlinIosArm64` — compiles.
- `cd web && npx vitest run` and `npm run check:reproducible` — all pass, "Identical".
