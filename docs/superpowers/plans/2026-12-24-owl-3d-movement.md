# The Owl in 3D, Part 2: Movement. Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The owl moves in four places, the same on Android, iPhone and the website: when the app opens, at sign-in, on empty screens, and on a completed challenge.

**Architecture:** Each movement is one WebP file holding its frames in a grid, drawn from the part 1 model. The apps show the still picture and, while a movement plays, the grid's frames in its place, in an order written in code. Frame 0 always means the still picture, so every movement starts and ends on it. A Python check keeps the files, the sizes and the frame order the same everywhere.

**Tech Stack:** three.js 0.170.0 (drawing only), Python standard library, Compose Multiplatform 1.12.2 resources, React + TypeScript + Vitest, Workbox.

**Spec:** `docs/superpowers/specs/2026-12-23-owl-3d-design.md` (approved). Part 1 is merged: PR #142.

## Global Constraints

- The opening keeps its length, 2.5 seconds, and a tap still skips it.
- The reading owl plays when the screen opens, then twice more with a pause of 6 seconds, then rests. It never loops for ever.
- The hop plays once each time the page opens on a completed challenge, archived ones included. That owl is plain.
- With animations turned off on the device, every owl is a still picture, and no clip is loaded.
- While a clip loads, or if it can't be loaded, the still picture shows.
- Things floating beside the owl don't move. The summer owl nods instead of blinking.
- Screen readers skip the owl. "Challenge complete!" is still read as text.
- Android: pictures and clips together at most 6 MB. If the clips are too large they get fewer frames; the pictures don't change.
- Website: at most 200 KB a clip, and never fetched before the page has finished loading.
- The top bar, the icons and the public pages don't move.
- No new dependency in any app. The owner sees every clip before it goes into an app.
- Gradle: `./gradlew --max-workers=1 -Dorg.gradle.jvmargs=-Xmx2g -Pkotlin.compiler.execution.strategy=in-process <tasks>`, one run at a time, never beside the website's checks.

## The movements

One step lasts 40 ms. A number is a frame in the grid, counted from 1; 0 is the still picture. Grids have 4 columns.

| Move | Owl | Files | Frame size | Frames | Steps |
|---|---|---|---|---|---|
| `turn` | face, 18 outfits | `turn-<occasion>.webp` | 264 px | 1-8 turn aside, 9-11 close the eyes | `1 2 3 4 5 6 7 8 8 8 8 8 8 7 6 5 4 3 2 1 0 0 0 9 10 11 11 10 9 0` |
| `page` | reading, plain and 18 outfits | `page.webp`, `page-<occasion>.webp` | 288 px | 1-10 a page turns, 11-13 close the eyes | `1 2 3 4 5 6 7 8 9 10 0 0 0 0 0 0 0 0 0 0 0 0 11 12 13 13 12 11 0` |
| `hop` | face, plain | `hop.webp` | 192 px | 1-27 | `1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20 21 22 23 24 25 26 27 0` |

| Move | Starts | Plays | Not started after |
|---|---|---|---|
| `turn` | 600 ms after the owl appears | once | 1,200 ms (it lasts 1,200 ms, and the opening fades at 2,500) |
| `page` | at once | 3 times, 6,000 ms apart | - |
| `hop` | 400 ms after the owl appears | once | - |

In the opening, the design says the owl "turns to you, then blinks", and also that every clip starts on the still picture. Both hold like this: the owl appears facing you, looks aside, turns back to you, and blinks.

## Review Focus

1. **A clip that arrives late in the opening** (slow connection): it doesn't start, and the still owl fades out as usual (Tasks 2 and 3).
2. **The hop after scrolling away and back, turning the phone, or coming back from a book:** the owl doesn't hop again (Task 2).
3. **A challenge that becomes complete, or stops being complete, while its page is open** (the goal is edited): the owl appears and hops once, or goes (Tasks 2 and 3).
4. **The outfit's picture failed and the plain owl stands in for it:** no dressed clip plays over the plain owl (Task 3).
5. **Leaving the screen, or tapping to skip, while a clip plays or loads:** everything stops, no error (Tasks 2 and 3).

## Files

| File | Job |
|---|---|
| `art/owl/3d/clips.js` (new) | The pose of every frame, and `clip()`, which draws a grid |
| `art/owl/3d/owl3d.js` | Gets the page that turns, hidden when the owl rests |
| `art/owl/pictures.py`, `test_pictures.py` | The list of clips, and their checks |
| `scripts/draw-owl.py`, `art/owl/3d/draw.html` | Draw the clips, and the owner's page |
| `shared/.../ui/components/OwlMotion.kt` (new) | The app's player |
| `shared/src/commonMain/composeResources/files/owl/` (new) | 38 clips |
| `web/src/brand/owlClips.ts` (new), `OwlPicture.tsx` | The website's player |
| `web/public/owl/` | The same 38 clips |

---

### Task 1: The clips, and the owner's page

**Files:**
- Create: `art/owl/3d/clips.js`
- Modify: `art/owl/3d/owl3d.js`, `art/owl/3d/draw.html`, `art/owl/pictures.py`, `scripts/draw-owl.py`
- Test: `art/owl/test_pictures.py`

**Interfaces:**
- Consumes: `makeOwl({reading, outfit})`, `pose(owl, {yaw, tilt, nod, lift, squash, shut, look, ears})`, `stage(size)`, `measure(g, size)` in `owl3d.js` (export the last two).
- Produces, in `pictures.py`:
  - `Move = namedtuple('Move', 'owl size frames steps')`, `MOVES: dict[str, Move]` with the table's values, `steps` as the string in the table
  - `Clip = namedtuple('Clip', 'path move outfit')`, `CLIPS: list[Clip]`, empty until Tasks 2 and 3
  - `moved(folder) -> list[Clip]`: the 38 clips under `folder`
  - `PLAYERS: list[str]`, empty until Tasks 2 and 3: the source files that must contain every move's `steps` string
  - `clip_problems(root, clips, players, manifest) -> list[str]`; `build-owl.py --check` prints these with the others
- Produces, in `clips.js`: `clip({ move, outfit, size, frames }) -> { blob, edge }`, a WebP at quality 0.86 with a transparent background.
- Manifest: a new key `clips`, `{path: {sha256, edge}}`; `edge` is the smallest gap of any frame to its own cell's border.

- [ ] **Step 1: Write the failing tests** in `test_pictures.py`, with the file's own temporary-folder helpers:
  - `test_there_is_a_clip_for_every_owl_that_moves`: `len(moved('x')) == 38`; it includes `x/turn-winter.webp`, `x/page.webp`, `x/hop.webp`, and neither `x/turn.webp` nor `x/hop-winter.webp`
  - `test_a_moves_steps_use_each_of_its_frames_and_end_on_the_still_owl`: for each move, the set of steps is `{0..frames}` and the last step is `0`
  - `test_the_turn_ends_before_the_opening_fades`: `1200 + 40 * len(steps) <= 2500`
  - `test_a_missing_changed_or_cut_off_clip_is_reported`: one problem for each; the edge limit is `MIN_EDGE`
  - `test_a_website_clip_over_200_kb_is_reported`: 200,000 bytes passes, 200,001 doesn't
  - `test_the_apps_pictures_and_clips_stay_under_six_megabytes`: 6,000,000 bytes under `shared/`, pictures and clips together
  - `test_a_player_with_other_steps_is_reported`: a player file without `MOVES['page'].steps` gives one problem naming the file and `page`

- [ ] **Step 2: Run them.** `python -m unittest discover -s art/owl`. Expected: FAIL, `pictures` has no `moved`.

- [ ] **Step 3: Implement the list and the check** in `pictures.py`; add `clips.js` to `MODEL_FILES`. Run Step 2's command. Expected: PASS.

- [ ] **Step 4: Add the page that turns** to `book()` in `owl3d.js`: a thin sheet the size of one page, hinged at the spine, kept in `root.userData.page` with `visible = false`. `turnPage(root, t)` shows it at `t` between 0 (flat on the right page) and 1 (flat on the left), bent most at 0.5; `t = null` hides it.

- [ ] **Step 5: Write the poses** in `clips.js`. Between two values, ease with the model's `smooth`.
  - `turn` 1-8: yaw 0 to -34, tilt 0 to 5, look 0 to -1, the sample's values. 9-11: shut 0.35, 0.8, 1.
  - `page` 1-10: `turnPage` at 0.05 to 0.95. 11-13: shut 0.35, 0.8, 1.
  - `hop`: the sample's `hop` keys (`art/owl/reference/3d-sample/owl.js`), read at 27 even points between its first and last frame.
  - For `summer`, `shut` becomes `nod`: 4, 9, 12 degrees.
  - Before the frames, `clip()` draws the owl at rest and throws if a pixel differs from the same owl drawn by `picture()`'s stage at that size. After the frames, it puts the pose back.

- [ ] **Step 6: Draw them.** `draw.html` runs `clip` for jobs that have a `move`. In `draw-owl.py`, `write()` also draws `CLIPS`, and `--clips DIR` writes `DIR/clips.html` with all 38 clips. On that page each owl plays from its still picture with the real steps and times, at its real size and at 260 px, on the light, sepia and dark backgrounds, with a "Play again" button for each row and one for all. The page shows each clip's KB and the total.
  Run: `python scripts/draw-owl.py`, then `git status --short art shared web docs androidApp iosApp store-listing`. Expected: no picture changed, only the manifest and the source files. A changed picture means the hidden page shows: fix it.

- [ ] **Step 7: Draw the owner's page.** `python scripts/draw-owl.py --clips art/owl/3d/preview`. Expected: 38 clips, none cut off, each at most 200 KB, the total at most 5,200 KB. If a turned owl is cut off, lower the turn for all outfits. If the total is too large, first use quality 0.8, then drop frames 2, 4 and 6 of `turn` and every second frame of `page`'s 1-10, and correct the steps so each pose keeps its time.

- [ ] **Step 8: Look at every clip** in screenshots taken in the middle of its movement: eyelids inside the glasses, hats following the head, the page not passing through the wings or an outfit, floating things still.

- [ ] **Step 9: Commit** `"Owl 3D: the movements, and a page to see them"`.

- [ ] **Step 10: STOP. Show the owner `clips.html` and wait for their OK.** Point out that the owl looks aside first in the opening. No clip goes into an app before this.

---

### Task 2: Android and iPhone

**Files:**
- Create: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/components/OwlMotion.kt`, 38 files in `shared/src/commonMain/composeResources/files/owl/`
- Modify: `OwlMascot.kt`, `LaunchIntro.kt`, `ui/activity/ReadingActivityScreen.kt`, `art/owl/pictures.py`, `.github/workflows/ios.yml`, `.github/workflows/android.yml`
- Test: `shared/src/commonTest/kotlin/com/mcosta/mybooks/ui/OwlMoveTest.kt`, `androidApp/src/test/kotlin/com/mcosta/mybooks/OwlMotionUiTest.kt`, `ReadingActivityFocusUiTest.kt`, `ScreenshotTest.kt`

**Interfaces:**
- Consumes: `moved(folder)`, `CLIPS`, `PLAYERS`, the steps; `Owl`, `owlPainter(owl, occasion)`, `LocalReduceMotion`.
- Produces:
  - `enum class OwlMove(val file: String, val owl: Owl, val steps: String, val rows: Int, val startMs: Int, val plays: Int, val latestMs: Int?)`: `TURN`, `PAGE`, `HOP`
  - `fun OwlMove.frameAt(ms: Int): Int?`: the frame `ms` after the move began, pauses included; `null` once all plays are over
  - `fun owlClipFile(move: OwlMove, occasion: Occasion?): String`, such as `files/owl/turn-winter.webp`
  - `val LocalOwlClips: ProvidableCompositionLocal<suspend (String) -> ImageBitmap?>`, by default `Res.readBytes(path).decodeToImageBitmap()` on `Dispatchers.Default`, and `null` on any failure except cancellation
  - `@Composable fun MovingOwl(move: OwlMove, modifier: Modifier = Modifier, occasion: Occasion? = null, reduceMotion: Boolean = LocalReduceMotion.current)`
  - `const val OWL_DONE_TAG = "owl-done"`: the completed challenge's owl

- [ ] **Step 1: Write the failing tests.**
  - `OwlMoveTest` (pure): `theTurnBeginsAndEndsOnTheStillOwl` (`frameAt(0) == 1`, `frameAt(1_199) == 0`, `frameAt(1_200) == null`); `theReadingOwlRestsBetweenPlaysAndStopsAfterThree` (`frameAt(1_160) == 0`, `frameAt(7_160) == 1`, `frameAt(14_320) == 1`, `frameAt(15_480) == null`); `theHopPlaysOnce`.
  - `OwlMotionUiTest` (native graphics; `LocalOwlClips` gives an all-red grid, and the test reads the pixel in the middle of the owl):
    - `theOwlMovesThenRests`: red at 100 ms of `PAGE`, not red at 16,000 ms
    - `withAnimationsOffTheOwlIsStillAndNoClipIsLoaded`: never red, the loader is never called
    - `aClipThatFailsLeavesTheStillOwl`: the loader gives `null`; the picture equals the still one
    - `aClipThatComesTooLateDoesNotStartTheTurn`: the loader answers after 1,300 ms; never red
    - `everyClipIsInTheApp`: the real loader gives a picture for `TURN` in every `Occasion`, `PAGE` plain and in every `Occasion`, and `HOP`
    - `skippingTheOpeningWhileTheOwlMovesIsClean`: tap at 900 ms; `onDone` is called once
  - `ReadingActivityFocusUiTest`:
    - `aCompletedChallengeShowsTheOwl`: for a year's challenge, one with dates and an archived one; `OWL_DONE_TAG` exists and "Challenge complete!" is still there
    - `anUnfinishedChallengeHasNoOwl`: also after the goal of a completed one is raised
    - `theOwlHopsOnceEvenAfterScrollingAwayAndBack`: the loader is called once

- [ ] **Step 2: Add the clips and see the tests fail.** In `pictures.py`: `CLIPS += moved('shared/src/commonMain/composeResources/files/owl')` and `OwlMotion.kt` in `PLAYERS`. Run `python scripts/draw-owl.py --only shared/src/commonMain/composeResources/files`, then `:shared:testAndroidHostTest --tests '*OwlMoveTest*'` and `:androidApp:testDebugUnitTest --tests '*OwlMotionUiTest*' --tests '*ReadingActivityFocusUiTest*'` in one Gradle call. Expected: compile errors on `OwlMove` and `MovingOwl`.

- [ ] **Step 3: Implement `OwlMotion.kt`.** One `LaunchedEffect(move, occasion)` loads the clip, waits until `startMs` after the owl appeared, gives up if `latestMs` has passed, then steps with `delay`, so nothing runs while the owl rests. Draw frame `n` with `drawImage` from column `(n - 1) % 4`, row `(n - 1) / 4`; draw the still picture for 0. No semantics. The grid is dropped when the last play ends.

- [ ] **Step 4: Use it.**
  - `OwlMascot` shows `MovingOwl(PAGE, occasion = occasion)` at 96 dp, keeping its tag.
  - `LaunchIntro` shows `MovingOwl(TURN, occasion = occasion, reduceMotion = reduceMotion)` at 88 dp, inside its present fade and growth.
  - `CurrentChallenge` and `DatedChallengeCard` show `MovingOwl(HOP)` at 64 dp with `OWL_DONE_TAG`, 8 dp left of the pace text, when the pace is `Pace.Complete`. Whether it has hopped is kept with `rememberSaveable` in the card: after it has, the still owl shows.

- [ ] **Step 5: Look for a clip in the built apps too.** Add `turn-winter` and `page` to the names in the three CI steps "The app holds the owl's pictures" (simulator, archive, Android).

- [ ] **Step 6: Run Step 2's Gradle call**, with `*SeasonalOwlTest*`, `*LaunchIntroUiTest*`, `*SignInGateUiTest*` and `*QuotesUiTest*` added, and `python scripts/build-owl.py --check`. Expected: BUILD SUCCESSFUL, `OWL OK`.

- [ ] **Step 7: Screenshots.** In `ScreenshotTest`, add a completed challenge in all 8 themes, and in one theme the opening at 1,000 ms and the empty shelf at 200 ms. Look at each.

- [ ] **Step 8: Commit** `"Owl 3D: the owl moves on Android and iPhone"`.

---

### Task 3: The website

**Files:**
- Create: `web/src/brand/owlClips.ts`, 38 files in `web/public/owl/`
- Modify: `web/src/brand/OwlPicture.tsx`, `Mascot.tsx`, `web/src/shell/LaunchIntro.tsx`, `web/src/year/ChallengesPage.tsx`, `web/src/theme.css`, `web/src/pwa/workbox.ts`, `art/owl/pictures.py`
- Test: `web/src/brand/owlClips.test.ts`, `OwlPicture.test.tsx`, `web/src/year/ChallengesPage.test.tsx`, `web/src/pwa/serviceWorker.test.ts`

**Interfaces:**
- Consumes: `moved(folder)`, `CLIPS`, `PLAYERS`, the steps; `owlSrc(kind, occasion?)`, `prefersReducedMotion()`.
- Produces:
  - `type OwlMove = 'turn' | 'page' | 'hop'`, `MOVES: Record<OwlMove, { steps: string; rows: number; startMs: number; plays: number; latestMs?: number }>`
  - `frameAt(move: OwlMove, ms: number): number | null`, as in Kotlin
  - `clipSrc(move: OwlMove, occasion?: Occasion): string`, such as `/MyBooksNewGeneration/app/owl/turn-winter.webp`
  - `OwlPicture` gets `move?: OwlMove` and `reducedMotion?: boolean` (by default `prefersReducedMotion()`)

- [ ] **Step 1: Write the failing tests.**
  - `owlClips.test.ts`: the three `OwlMoveTest` cases with the same numbers, and `everyClipExists` (38 files in `web/public/owl`)
  - `OwlPicture.test.tsx`, with fake timers and a stubbed `Image`:
    - `theOwlMovesThenRests`: while `page` plays, the image's `background-image` is `clipSrc('page')`; after 16,000 ms it is empty
    - `withAnimationsOffNoClipIsAskedFor`
    - `aClipThatFailsLeavesTheStillOwl`
    - `aClipThatComesTooLateDoesNotStartTheTurn`: it arrives at 1,300 ms
    - `noDressedClipOverThePlainOwl`: the outfit's picture failed, its clip loads; nothing plays
    - `theClipWaitsForThePageToLoad`: with `document.readyState` `'loading'`, nothing is asked for until the window's `load`
    - `leavingStopsTheOwl`: after unmount, no timers are left (`vi.getTimerCount() === 0`)
  - `ChallengesPage.test.tsx`: `aCompletedChallengeShowsTheOwl` (a year's, one with dates, an archived one) and `anUnfinishedChallengeHasNoOwl`, also after its goal is raised
  - `serviceWorker.test.ts`: the owls' rule matches `owl/turn-winter.webp` and keeps 12 files; no clip is precached

- [ ] **Step 2: Add the clips and see the tests fail.** In `pictures.py`: `CLIPS += moved('web/public/owl')` and `owlClips.ts` in `PLAYERS`. Run `python scripts/draw-owl.py --only web/public/owl`, then in `web/`: `npx vitest run src/brand src/year/ChallengesPage.test.tsx src/pwa`. Expected: FAIL, `./owlClips` doesn't exist.

- [ ] **Step 3: Implement the player** in `OwlPicture.tsx`. The same `<img>` shows the grid as its background: `background-size: 400% <rows * 100>%`, the frame's column and row as `background-position` percentages, and `object-position: -9999px 0`, which moves the still picture out of the box. So nothing moves on the page and the two are never on top of each other. The clip is loaded with `new Image()` and `decode()` where the browser has it.

- [ ] **Step 4: Use it.**
  - `Mascot`: `move="page"`. `LaunchIntro`: `move="turn"` and its own `reducedMotion`.
  - `ChallengesPage`: `<OwlPicture kind="face" move="hop" size={64} className="challenge-card__owl" />` left of the pace text, 0.5rem apart and centred on it, in both cards, when the pace is `complete`.
  - `workbox.ts`: `mybooks-owls` keeps 12 files (the day's two dressed owls and their clips, the plain ones, and the hop).

- [ ] **Step 5: Run Step 2's tests, then `npx tsc -b` and `npx eslint .`.** Expected: PASS, 0 errors.

- [ ] **Step 6: Screenshots** at 390 and 1280 px in all 8 themes: a completed year's challenge and one with dates. In one theme: the opening at 1,000 ms, sign-in and an empty Library in mid-movement. With reduced motion on, and with `**/owl/{turn,page,hop}*` blocked, the still owls show.

- [ ] **Step 7: Commit** `"Owl 3D: the owl moves on the website"`.

---

## Final checks

One after the other:

1. `python -m unittest discover -s art/owl`, `python scripts/build-owl.py --check`, `python scripts/check-public-pages.py`. Expected: OK, `OWL OK`, `PUBLIC PAGES OK`.
2. In `web/`: `npx vitest run` beside `npx tsc -b` and `npx eslint .`, then `npm run check:reproducible`. Expected: all pass, `Identical`.
3. Gradle: `:shared:testAndroidHostTest :androidApp:testDebugUnitTest :shared:compileKotlinIosSimulatorArm64 :androidApp:assembleDebug`; then, as its own run, `:androidReader:lintDebug :androidApp:lintDebug`. Expected: BUILD SUCCESSFUL.
4. The debug APK compared with main's (57.7 MB). Expected: at most 5.3 MB more.
5. Show the owner the screenshots, then ask before pushing, opening the PR, merging or installing. After installing, check on the phone that the opening is smooth.
