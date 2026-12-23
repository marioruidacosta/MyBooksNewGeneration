# The Owl in 3D, Part 1: Pictures. Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the flat owls and icons in both apps and on the public website with still pictures of one 3D model, plain and in all 18 outfits.

**Architecture:** One three.js model in `art/owl/3d/` draws every picture. `scripts/draw-owl.py` serves it to headless Edge on this computer, receives the finished pictures, and writes them into the repo with a manifest of hashes. The apps only load picture files: Compose resources in the shared Kotlin code, and `web/public/owl/` on the website.

**Tech Stack:** three.js 0.170.0 (drawing only), Python standard library, Compose Multiplatform resources 1.12.2, React/Vite/Workbox, GitHub Actions.

**Spec:** `docs/superpowers/specs/2026-12-23-owl-3d-design.md` (this plan is its "Pictures" part; movement gets its own plan)

## Global Constraints

- Same shape, colours and glasses as today, with the sample's dark ears (`#4a3518`).
- No change to the 18 occasions, their dates or greetings. No movement added in this part.
- **The owner sees all 38 pictures and the icon, and says yes, before any of them goes into an app (end of Task 2).**
- These stay flat: `web/public/favicon.svg`, `docs/favicon.svg`, `ic_launcher_monochrome.xml`, `ic_notification.xml`.
- three.js is used only by the drawing script and never shipped.
- CI checks use Python's standard library only, and no browser.
- Pictures shipped in Android: at most 1 MB in all, which leaves 5 of the design's 6 MB for Part 2's clips.
- If an outfit can't be loaded, the plain owl shows. Screen readers skip the owl.
- One Gradle run at a time, never alongside web checks: `./gradlew --max-workers=1 -Dorg.gradle.jvmargs=-Xmx2g -Pkotlin.compiler.execution.strategy=in-process <tasks>`. Lint is its own run.
- LF line endings. Commits end with `Co-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>`.

## Review Focus

1. **The website offline, or an outfit file that fails:** the plain owl, never a broken-image mark; if that fails too, no endless reloading (Task 5).
2. **A wide outfit** (hammer, fireworks, sun) or a tall hat: nothing is cut off at the picture's edge (Task 1's check, applied in Task 2).
3. **Launchers that crop the icon to a circle:** ears and glasses stay whole (Task 3).
4. **iPhone:** Compose crashes on a missing picture, so the built app must really contain the owls (Task 4).
5. **A slow first load of the website:** the name must not jump when the owl arrives (Task 5).

## Files

| File | Job |
|---|---|
| `art/owl/3d/owl3d.js` | The owl, the reading owl and its book, the poses, the lights and camera |
| `art/owl/3d/outfits.js` | The 18 outfits |
| `art/owl/3d/draw.html` | The page Edge opens: draws what it is asked for and posts it back |
| `art/owl/3d/package.json`, `package-lock.json` | three 0.170.0, exact |
| `art/owl/pictures.py` | The list of pictures, and the check (standard library) |
| `art/owl/3d/pictures.json` | The manifest: the model's hash; each picture's hash, reach and edge |
| `scripts/draw-owl.py` | Draws the pictures and the owner's page |
| `scripts/build-owl.py` | Still builds the flat icons; `--check` also runs the pictures' check |

---

### Task 1: The model, the drawing script and the check

**Files:**
- Create: `art/owl/3d/{owl3d.js,outfits.js,draw.html,package.json,package-lock.json,.gitignore}`, `art/owl/pictures.py`, `art/owl/test_pictures.py`, `scripts/draw-owl.py`
- Modify: `scripts/build-owl.py` (`check()`), `.github/workflows/public-checks.yml`

**Interfaces:**
- Produces, in `art/owl/pictures.py`:
  - `OCCASIONS: tuple[str, ...]`: the 18 ids, in the order of `owl.SEASONAL`
  - `Picture = namedtuple('Picture', 'path owl outfit size kind')`: `owl` is `'face'` or `'reading'`; `outfit` is an id or `None`; `kind` is `'clear'` (transparent WebP), `'teal'` (PNG without alpha, the owl placed as in today's icon), `'maskable'` (the same, smaller owl) or `'adaptive'` (transparent WebP at Android's icon scale)
  - `PICTURES: list[Picture]`: empty for now; Tasks 3 to 5 add their own rows
  - `model_hash() -> str`: SHA-256 over `owl3d.js`, `outfits.js`, `draw.html` and `package-lock.json`, with CRLF read as LF
  - `problems(root, pictures, manifest) -> list[str]`
- Produces, in `owl3d.js`: `makeOwl({ reading: boolean, outfit: string | null })` and `picture({ owl, outfit, size, kind }) -> { blob, reach, edge }`. `reach` is the farthest owl pixel from the centre, as a share of the size. `edge` is the smallest gap between the owl and the picture's border, in px.
- Produces, in `outfits.js`: `OUTFITS: Record<string, { head?(parent), body?(parent), beside?(parent), reading?(parent) }>`, empty for now. `head` parts move with the head. `reading`, when present, replaces the outfit's `body` on the reading owl.
- Produces: `python scripts/draw-owl.py [--only PREFIX] [--page DIR]`

- [ ] **Step 1: Write the failing tests** in `art/owl/test_pictures.py` (`unittest`, temporary folders, made-up picture bytes)
  - `test_a_picture_from_an_older_model_is_reported`: manifest model `'old'` gives one problem containing `drawn from an older model`
  - `test_a_changed_or_missing_picture_is_reported`: a file with other bytes gives `does not match`, and no file gives `is missing`
  - `test_a_cut_off_picture_is_reported`: `edge` 1 gives `cut off at the edge`; `edge` 2 gives nothing
  - `test_an_icon_outside_the_safe_area_is_reported`: `adaptive` with `reach` above 33/108, or `maskable` with `reach` above 0.40, gives `outside the safe area`; exactly at the limit gives nothing
  - `test_the_android_pictures_stay_under_one_megabyte`: files under `shared/` totalling 1,000,001 bytes give `over 1 MB`
  - `test_everything_current_gives_no_problem`: `[]`

- [ ] **Step 2: Run them.** `python -m unittest discover -s art/owl -v`. Expected: ERROR, no module named `pictures`.

- [ ] **Step 3: Write `pictures.py`** to the interface above. Run Step 2 again. Expected: 6 tests, OK.

- [ ] **Step 4: Join the check to CI.** `build-owl.py`'s `check()` adds `pictures.problems(ROOT, PICTURES, <pictures.json>)` to its own list. An empty `PICTURES` needs no manifest. `public-checks.yml` gets the step `python3 -m unittest discover -s art/owl` before the owl check.
  Run: `python scripts/build-owl.py --check`. Expected: `OWL OK`.

- [ ] **Step 5: Build the model.** Copy `art/owl/reference/3d-sample/owl.js` to `owl3d.js` (the reference stays: its clips are Part 2's starting point). Keep its colours, lights, camera, `pose()`, and drawing at 2× then scaling down. Add:
  - the reading owl: the same owl at `owl.READING_OWL`'s scale and place, two wings holding the book, and an open book from `owl.BOOK_PAGES` (cover `#2F5D50`, pages `#FBF7F0`, curved pages with real thickness)
  - the head as its own group (ears, eyes, glasses, beak), so hats can follow it in Part 2

- [ ] **Step 6: Write `draw-owl.py` and `draw.html`.**
  - Run `NODE_USE_SYSTEM_CA=1 npm ci --ignore-scripts` in `art/owl/3d` if `node_modules` is missing. `.gitignore` there lists `node_modules/` and `preview/`.
  - Serve `art/owl/3d` with `http.server` on `127.0.0.1` and a free port, with `.js` set to `text/javascript` explicitly (Windows' registry can say otherwise). `draw.html` uses an import map for `three` and `three/addons/`, so no bundler is needed.
  - Open Edge as `build-owl.py` does, plus `--enable-unsafe-swiftshader --use-angle=swiftshader`. The page posts each picture back, then posts that it is done. Stop only the Edge started here, and fail after 10 minutes.
  - `clear` and `adaptive` are WebP at quality 0.92. `teal` and `maskable` arrive as raw RGB and are written by `rgb_png(width, height, rgb: bytes) -> bytes` with `zlib`, so they never have an alpha channel.
  - Write `pictures.json` with sorted keys and LF. `--only` redraws paths starting with PREFIX and stops with an error if the model has changed since the others were drawn.
  - `--page DIR` writes `DIR/owls.html` and its pictures, and touches nothing else.

- [ ] **Step 7: Draw the two plain owls.** `python scripts/draw-owl.py --page art/owl/3d/preview`, then look at both beside `owl-face.svg` and `owl-reading.svg`. Expected: same proportions, book clear, no speckled shadows, `edge` at least 2.

- [ ] **Step 8: Commit** `"Owl 3D: the model, the reading owl, and the script that draws them"`.

---

### Task 2: The 18 outfits, and the owner's OK

**Files:**
- Modify: `art/owl/3d/outfits.js`, `scripts/draw-owl.py` (the page), `art/owl/test_pictures.py`

**Interfaces:**
- Consumes: `OUTFITS`, `picture()`, `OCCASIONS`, `--page`
- Produces: all 18 entries in `OUTFITS`, and `art/owl/3d/preview/owls.html`

- [ ] **Step 1: Write the failing test** `test_every_occasion_has_an_outfit`: the top-level keys of `OUTFITS`, read from `outfits.js` as text, equal `OCCASIONS` in order. Run the unittest command. Expected: FAIL, 18 missing.

- [ ] **Step 2: Make `--page` strict.** It fails, naming the picture, when `edge` is below 2 px, or when an outfit's picture has the same pixels as the plain owl.

- [ ] **Step 3: Model the outfits** from the shapes and colours in `owl.SEASONAL` and `owl.SEASONAL_READING`. Hats, crowns, masks, sunglasses and feathers go in `head`; scarves, sashes, the mantle, the egg and held things in `body`; anything floating in `beside`.

  | Outfit | In 3D |
  |---|---|
  | christmas | Red Santa hat, white brim and pompom |
  | three-kings | Gold crown with jewels |
  | carnival | Purple mask with gold edge, two feathers; confetti beside |
  | easter | Painted egg on the belly |
  | winter | Blue striped scarf with fringe; snowflakes beside |
  | spring | Flowers and leaves; yellow butterfly |
  | summer | Red-rimmed sunglasses hiding the eyes; sun beside |
  | autumn | Orange leaf on the head; two leaves beside |
  | new-year | Purple party hat; fireworks and confetti beside |
  | freedom-day | Red carnation |
  | workers-day | Yellow hard hat; hammer |
  | corpus-christi | Gold monstrance |
  | portugal-day | Green and red scarf with the gold sphere |
  | assumption | Crown of 7 stars |
  | republic-day | Green and red sash |
  | all-saints | Lit candle with a glow |
  | restoration-day | Small gold royal crown |
  | immaculate-conception | Blue mantle with stars |

  `winter`, `easter`, `portugal-day` and `republic-day` get a `reading` version, placed as in `SEASONAL_READING`, so the book stays clear.

- [ ] **Step 4: Run the test and draw the page.** Expected: the unittest passes and the page is written with no picture refused.

- [ ] **Step 5: Finish the owner's page.** `owls.html` shows all 38 pictures, each named, on the app's light, sepia and dark backgrounds, with today's flat owl beside each. Faces appear at 32 and 88 px, reading owls at 96 px. A last row shows the icon as a circle, a rounded square and a square, and Android's icon with its safe circle drawn on it.

- [ ] **Step 6: Check every picture on every background.** Fix any outfit that covers the eyes (except the sunglasses), covers the book, or disappears into a background. Look hardest at the dark ears on dark and the white snowflakes on light.

- [ ] **Step 7: Commit** `"Owl 3D: the 18 outfits"`.

- [ ] **Step 8: STOP.** Open the page for the owner and ask for an OK. Change what they ask, redraw, commit, and ask again. Don't start Task 3 without a yes.

---

### Task 3: The icons

**Files:**
- Modify: `art/owl/pictures.py`, `scripts/build-owl.py`, `.github/workflows/ios.yml`, `store-listing/README.md`, `store-listing/source/feature.html`
- Create: `androidApp/src/main/res/drawable-xxxhdpi/ic_launcher_foreground.webp`, `iosApp/icon.png`
- Redraw: `web/public/{icon-512,icon-192,apple-touch-icon,icon-maskable-512}.png`, `store-listing/icon-512.png`
- Delete: `androidApp/src/main/res/drawable/ic_launcher_foreground.xml`, `iosApp/icon.svg`, `store-listing/source/icon.html`

**Interfaces:**
- Consumes: `Picture`, `PICTURES`, `draw-owl.py`

- [ ] **Step 1: Add the icon rows to `PICTURES`** (all plain face): the Android foreground at 432 px `adaptive`; `iosApp/icon.png` at 1024 `teal`; `icon-512`, `icon-192`, `apple-touch-icon` (180) and the store's `icon-512` as `teal`; `icon-maskable-512` as `maskable`.
  Run: `python scripts/build-owl.py --check`. Expected: FAIL. The new files are missing and the old PNGs don't match.

- [ ] **Step 2: Remove the flat versions from `build-owl.py`:** the foreground vector, `iosApp/icon.svg`, `png_outputs()`, `png()` and the safe-area code that only they used. The flat favicon, one-colour and notification icons stay.

- [ ] **Step 3: Draw them.** `python scripts/draw-owl.py`, then the check. Expected: `OWL OK`, which also proves the safe areas.

- [ ] **Step 4: Update what used the old files.** In `ios.yml`, the icon step becomes `cp iosApp/icon.png "$icon"` and `librsvg` is no longer installed. `feature.html` uses `../../art/owl/owl-reading.svg`: the same drawing, so the store's banner doesn't change. `store-listing/README.md` says the icon comes from `scripts/draw-owl.py` and must be uploaded to Google Play by hand.

- [ ] **Step 5: Test.** In `web/`: `npx vitest run src/pwa/installable.test.ts`. Expected: PASS (sizes right, no alpha). Then Gradle `:androidApp:processDebugResources`. Expected: BUILD SUCCESSFUL.

- [ ] **Step 6: Commit** `"Owl 3D: the app icons"`.

---

### Task 4: Android and iPhone

**Files:**
- Create: `shared/src/commonMain/composeResources/drawable/*.webp` (57 files)
- Modify: `gradle/libs.versions.toml`, `shared/build.gradle.kts`, `shared/.../ui/components/OwlMascot.kt`, `shared/.../ui/components/LaunchIntro.kt`, `art/owl/pictures.py`, `scripts/build-owl.py` (drop `kotlin()`), `.github/workflows/ios.yml`
- Delete: `shared/.../ui/components/OwlArt.kt`
- Test: `androidApp/src/test/kotlin/com/mcosta/mybooks/SeasonalOwlTest.kt`

**Interfaces:**
- Produces, in `OwlMascot.kt`:
  - `enum class Owl(val file: String) { FACE("owl_face"), READING("owl_reading"), TITLE("owl_title") }`
  - `fun owlFile(owl: Owl, occasion: Occasion?): String`, from `occasion.id` with `-` written as `_`, for example `owl_face_three_kings`
  - `@Composable fun owlPainter(owl: Owl, occasion: Occasion? = null): Painter`
- `OwlMascot`, `OwlTitle`, their tags and their sizes don't change.

- [ ] **Step 1: Set up picture files in shared code.** Add `org.jetbrains.compose.components:components-resources` at `composeMultiplatform` to the version catalog and to `commonMain`. In `kotlin { android { } }` add `androidResources.enable = true`: without it the app compiles and then crashes on the first owl. Set `compose.resources { packageOfResClass = "com.mcosta.mybooks.resources" }`.

- [ ] **Step 2: Add the rows to `PICTURES` and draw.** `owl_face*` and `owl_reading*` at 384 px (96 dp on the sharpest phones), and `owl_title*` (the face) at 128 px, because Android shrinks a large picture to 32 dp roughly. Each is plain plus the 18 outfits, with `-` written as `_`.
  Run: `python scripts/draw-owl.py --only shared/`, then the check. Expected: `OWL OK`, with the total under 1 MB.

- [ ] **Step 3: Rewrite `SeasonalOwlTest`** with `@GraphicsMode(NATIVE)`, as in `ScreenshotTest`
  - `everyOccasionHasItsOwnPicture`: for each `Owl` and each `Occasion`, `owlFile` names a file that exists in `../shared/src/commonMain/composeResources/drawable`
  - `everyOccasionDrawsADifferentOwl`: draws the plain and 18 dressed pictures of each `Owl` through `owlPainter`; all 19 differ and none is blank
  - `anUnknownOutfitShowsThePlainOwl`: the lookup, given `owl_face_nothing`, returns the plain face

  Run it alone. Expected: FAIL to compile, `owlFile` unresolved.

- [ ] **Step 4: Implement.** `owlPainter` looks the name up in `Res.allDrawableResources` and falls back to that owl's plain picture. `OwlMascot`, `OwlTitle` and `LaunchIntro` use it, with `contentDescription = null` as today. Delete `OwlArt.kt`, the two `Occasion.owlFace`/`readingOwl` lists, and `kotlin()` in `build-owl.py`.

- [ ] **Step 5: Run the owl's tests in one Gradle call:** `:androidApp:testDebugUnitTest --tests '*SeasonalOwlTest' --tests '*HomeAndMoreUiTest' --tests '*QuotesUiTest' --tests '*SignInGateUiTest'`. Expected: PASS.

- [ ] **Step 6: Make CI prove the iPhone app contains the owls.** After "Simulator build", add a step that fails unless `owl_face.webp` and `owl_reading_christmas.webp` are inside the built `.app`:
  `find ~/Library/Developer/Xcode/DerivedData -path '*.app/compose-resources/*' -name <file> | grep -q .`
  This can only run on the PR. Locally, run `:shared:compileKotlinIosSimulatorArm64`. Expected: BUILD SUCCESSFUL.

- [ ] **Step 7: Take screenshots** of the opening, sign-in, empty Library, empty Quotes and the top bar in light, sepia and dark with `ScreenshotTest`, and look at each.

- [ ] **Step 8: Commit** `"Owl 3D: Android and iPhone show the new owls"`.

---

### Task 5: The website and the public pages

**Files:**
- Create: `web/src/brand/Owl.tsx`, `web/src/brand/Owl.test.tsx`, `web/public/owl/*.webp` (38), `docs/owl.webp`, `docs/owl-face.webp`, `docs/owl-face-<id>.webp` (18)
- Rewrite: `web/src/brand/owl.ts` (by hand now, no longer generated)
- Modify: `web/src/brand/{occasion.ts,Mascot.tsx}`, `web/src/shell/LaunchIntro.tsx`, `web/src/App.tsx`, `web/src/pwa/workbox.ts`, `web/scripts/check-reproducible-build.mjs`, `docs/occasion.js`, `docs/{index,community-rules,delete-account,privacy,test}.html`, `art/owl/{pictures.py,owl.py}`, `scripts/build-owl.py`
- Delete: `docs/owl.svg`, `docs/owl-face*.svg`
- Test: `App.test.tsx`, `auth/SignIn.test.tsx`, `shell/LaunchIntro.test.tsx`, `brand/owl.test.ts`, `brand/occasion.test.ts`, `pwa/serviceWorker.test.ts`

**Interfaces:**
- Produces, in `owl.ts`: `type OwlKind = 'face' | 'reading'` and `owlSrc(kind: OwlKind, occasion?: Occasion): string`, which gives `${import.meta.env.BASE_URL}owl/face-christmas.webp`
- Produces, in `Owl.tsx`: `<Owl kind occasion? size? className? />`, an `<img alt="">` where `size` sets both width and height
- `occasion.ts`: `OCCASIONS` becomes `as const` and `Occasion` is `(typeof OCCASIONS)[number]`. `seasonalOwlSvg` and `seasonalReadingOwlSvg` go.

- [ ] **Step 1: Write the failing tests**
  - `Owl.test.tsx`
    - `showsTheOutfitOfTheDay`: `src` is `owlSrc('face', 'christmas')` and `alt` is `''`
    - `anOutfitThatFailsShowsThePlainOwl`: after an `error` event, `src` is `owlSrc('face')`
    - `aPlainOwlThatFailsIsNotAskedForAgain`: after a second `error`, `src` hasn't changed
    - `anotherOutfitIsTriedAfterAFailure`: after an error, a new `occasion` shows its own picture
    - `everyOwlHasItsPicture`: all 38 files exist in `web/public/owl`
  - `LaunchIntro.test.tsx`, `theOwlKeepsItsPlaceWhileItLoads`: the `.launch-intro__owl` rule in `theme.css` sets both `width` and `height`
  - `serviceWorker.test.ts`, `keepsThePlainOwlsAndTheDaysOwl`: the precache patterns include `owl/face.webp` and `owl/reading.webp` and no other owl; a rule matches `/MyBooksNewGeneration/app/owl/face-winter.webp` on the same origin only. The new rule goes last, because the existing tests find the others by position; their count goes from 3 to 4.
  - `occasion.test.ts`, `thePublicPagesOwlFallsBackToThePlainOne`: with an `img[data-seasonal]` on the page, running `docs/occasion.js` sets `owl-face-<today's id>.webp`; an `error` event sets `owl-face.webp`, once
  - `owl.test.ts`: `index.html` shows `owl-face.webp`, and every `src` of an owl on the five public pages is a file that exists in `docs/`
  - `App`, `SignIn` and `LaunchIntro` tests: compare with `owlSrc(...)` instead of the drawings

- [ ] **Step 2: Run them.** `npx vitest run src/brand src/shell/LaunchIntro.test.tsx src/pwa src/auth/SignIn.test.tsx src/App.test.tsx`. Expected: FAIL, `Owl` and `owlSrc` don't exist. `theOwlKeepsItsPlaceWhileItLoads` already passes: it protects a rule that is now needed.

- [ ] **Step 3: Add the rows to `PICTURES` and draw.** `web/public/owl/` at 384 px; `docs/owl-face*.webp` at 176 px (shown at 44) and `docs/owl.webp` (reading) at 256 px (shown at 64).
  Run: `python scripts/draw-owl.py --only web/public/owl`, then `--only docs/`, then the check.

- [ ] **Step 4: Implement the website.** `Mascot`, `LaunchIntro` and the header in `App.tsx` use `<Owl>`. `workbox.ts` gets the two precached files and one rule for the day's owl: `StaleWhileRevalidate`, cache `mybooks-owls`, at most 8 files, only status 200. With it, the day's owl shows at once from the second visit. `check-reproducible-build.mjs` requires the two plain owls in the precache list and refuses any other `owl/` file. Update the local, uncommitted `web/src/preview.tsx` too.

- [ ] **Step 5: Implement the public pages** as the tests describe. In `occasion.js`, set `onerror` before `src`.

- [ ] **Step 6: Clear out the flat seasonal drawings.** Remove `typescript()`, the seasonal functions and the `docs/owl*.svg` outputs from `build-owl.py`, and `SEASONAL` and `SEASONAL_READING` from `owl.py`. Keep `FACE`, `READING_OWL`, `BOOK_PAGES` and the one-colour shapes.
  Run: `git grep -nE "OWL_(FACE|READING)|seasonal(Reading)?OwlSvg|svgUrl|OwlArt|owl(-face[a-z-]*)?\.svg" -- . ':!docs/superpowers'`. Expected: only `art/owl/owl-face.svg`, `art/owl/owl-reading.svg` and their users.

- [ ] **Step 7: Run Step 2's tests, then `npx tsc -b` and `npx eslint .`.** Expected: PASS, 0 errors.

- [ ] **Step 8: Take screenshots** of the opening, sign-in, an empty Library, empty Quotes and the header at 390 and 1280 px, plus the public home page and privacy page, in every theme, and look at each. Then block `**/owl/*-*.webp` and check that the plain owl shows.

- [ ] **Step 9: Commit** `"Owl 3D: the website and the public pages show the new owls"`.

---

## Final checks

One after the other, never together:

1. `python -m unittest discover -s art/owl`, `python scripts/build-owl.py --check`, `python scripts/check-public-pages.py`. Expected: OK, `OWL OK`, `PUBLIC PAGES OK`.
2. In `web/`: `npx vitest run`, `npx tsc -b`, `npx eslint .`, `npm run check:reproducible`. Expected: all pass, `Identical`. Note the size of the main JS file before and after; the design expects about 100 KB less.
3. Gradle: the full Android tests and the iOS compile; then, as its own run, `:androidReader:lintDebug :androidApp:lintDebug`. Expected: BUILD SUCCESSFUL, 0 lint errors.
4. Compare the debug APK's size with main's. Expected: at most 1 MB more.
5. Show the owner the screenshots, then ask before pushing, opening the PR, merging or installing. After the merge, remind them to upload `store-listing/icon-512.png` to Google Play.
