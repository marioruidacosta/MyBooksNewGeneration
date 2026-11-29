# Android Themes Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Settings → Appearance offers the website's seven looks (plus the wallpaper's colours) as a Theme list, kept on the device.

**Architecture:** A `Look` enum and one palette per website look (colours copied from `web/src/theme.css`) mapped onto Material 3 colour schemes in `ui/theme/Looks.kt`. `Appearance` stores the chosen look in the device's own settings (migrating the old wallpaper switch); `MyBooksTheme(look)` picks the scheme and the status-bar icon colour; Settings shows a radio list.

**Tech Stack:** Kotlin Multiplatform, Compose Multiplatform Material 3, multiplatform-settings (`SettingsPreferences`), kotlin.test, Robolectric for the UI test.

**Spec:** `docs/superpowers/specs/2026-11-29-android-themes-design.md`

## Global Constraints

- Looks and labels, in this order: Paper, Night, Midnight, Bordeaux, Sepia, Sage, Pop Art, My wallpaper's colours.
- Paper is the default and is today's book colours, light or dark as the phone is set (`BookLight` / `BookDark`).
- Night, Midnight, Bordeaux are always dark; Sepia, Sage, Pop Art are always light.
- My wallpaper's colours only where `supportsWallpaperColors` (Android 12+); where `platformColorScheme` gives null it shows Paper.
- Kept on the device only (`Appearance` over `SettingsPreferences`), never in the synced `DbPreferences`.
- After the update nothing changes until a look is picked: the old key `appearance.followWallpaper` = "true" means the wallpaper look; otherwise Paper.
- Pop Art is colours only (no dots, no outlines). The ebook reader's page colours and the launch intro are not touched.

## Review Focus

- A dark look on a phone in light mode (and the reverse): status-bar icons must stay visible (light icons on Night) — Task 2 test `systemBarIconsFollowTheLookNotThePhone`.
- Text on every look, light and dark phone: body text and button text readable (contrast ≥ 4.5) — Task 1 test `textIsReadableOnEveryLook`.
- A stored look name the app no longer knows (or garbage) must open in Paper, not crash — Task 2 test `anUnknownStoredLookIsPaper`.
- A phone without wallpaper colours (Android < 12, iOS): the wallpaper look is not offered, and a stored wallpaper look shows Paper — Task 2 test `wallpaperLookWithoutWallpaperColoursIsPaper` and Task 3 test.
- Switching looks recolours the open screens at once, without restarting — Task 3 UI test clicks a look and reads a colour.

---

### Task 1: The looks and their colours

**Files:**
- Create: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/theme/Looks.kt`
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/theme/Theme.kt` (make `BookLight` / `BookDark` `internal` so Looks.kt can use them)
- Test: `shared/src/commonTest/kotlin/com/mcosta/mybooks/ui/theme/LooksTest.kt`

**Interfaces:**
- Produces:
  - `enum class Look(val label: String) { PAPER("Paper"), NIGHT("Night"), MIDNIGHT("Midnight"), BORDEAUX("Bordeaux"), SEPIA("Sepia"), SAGE("Sage"), POP_ART("Pop Art"), WALLPAPER("My wallpaper's colours") }`
  - `fun Look.isDark(systemDark: Boolean): Boolean` — NIGHT/MIDNIGHT/BORDEAUX true; SEPIA/SAGE/POP_ART false; PAPER/WALLPAPER = systemDark.
  - `fun lookColors(look: Look, systemDark: Boolean): ColorScheme` — PAPER and WALLPAPER give `BookDark`/`BookLight` by `systemDark` (the wallpaper scheme itself is chosen in Task 2).

- [ ] **Step 1: Write the failing tests** (`LooksTest`)

```kotlin
@Test fun everyWebsiteLookHasItsPaperAndAccent() {
    val expected = mapOf(
        Look.NIGHT to (0xFF0F1C18 to 0xFFD9A54A), Look.MIDNIGHT to (0xFF0E1522 to 0xFFD9A54A),
        Look.BORDEAUX to (0xFF1C0F13 to 0xFFD6A757), Look.SEPIA to (0xFFF3E9D2 to 0xFF8B2E2A),
        Look.SAGE to (0xFFEEF1E6 to 0xFFA44A26), Look.POP_ART to (0xFFFFF4D1 to 0xFFC8102E),
    )
    for ((look, colors) in expected) for (systemDark in listOf(false, true)) {
        val scheme = lookColors(look, systemDark)
        assertEquals(Color(colors.first), scheme.background, "$look background")
        assertEquals(Color(colors.first), scheme.surface, "$look surface")
        assertEquals(Color(colors.second), scheme.primary, "$look primary")
    }
}
@Test fun paperFollowsThePhone() {
    assertEquals(Color(0xFFFBF7F0), lookColors(Look.PAPER, systemDark = false).background)
    assertEquals(Color(0xFF16130F), lookColors(Look.PAPER, systemDark = true).background)
}
@Test fun darkLooksAreDarkWhateverThePhoneSays() {
    assertTrue(Look.NIGHT.isDark(systemDark = false)); assertFalse(Look.SEPIA.isDark(systemDark = true))
    assertTrue(Look.PAPER.isDark(systemDark = true)); assertFalse(Look.PAPER.isDark(systemDark = false))
}
@Test fun textIsReadableOnEveryLook() {
    fun contrast(a: Color, b: Color): Double { val (l1, l2) = listOf(a.luminance(), b.luminance()).sortedDescending(); return (l1 + 0.05) / (l2 + 0.05) }
    for (look in Look.entries) for (systemDark in listOf(false, true)) {
        val s = lookColors(look, systemDark)
        assertTrue(contrast(s.onBackground, s.background) >= 4.5, "$look text")
        assertTrue(contrast(s.onPrimary, s.primary) >= 4.5, "$look buttons")
        assertTrue(contrast(s.onSurfaceVariant, s.surface) >= 4.5, "$look secondary text")
    }
}
@Test fun theListIsInTheWebsitesOrder() {
    assertEquals(listOf("Paper", "Night", "Midnight", "Bordeaux", "Sepia", "Sage", "Pop Art", "My wallpaper's colours"), Look.entries.map { it.label })
}
```

- [ ] **Step 2: Run to see them fail**

Run: `./gradlew :shared:testAndroidHostTest --tests "com.mcosta.mybooks.ui.theme.LooksTest"`
Expected: compilation failure (`Look`, `lookColors` unresolved).

- [ ] **Step 3: Implement `Looks.kt`**

One private palette per website look with the website's tokens (`--paper`, `--paper-low`, `--paper-deep`, `--paper-deeper`, `--field`, `--ink`, `--ink-soft`, `--rule`, `--rule-strong`, `--teal`, `--on-teal`, `--teal-soft`, `--on-teal-soft`, `--gold`, `--error`) copied from `web/src/theme.css` (`:root[data-theme='night']`, `[data-palette='midnight']`, `[data-palette='bordeaux']` — their `--error` is Night's `#f2a39b` —, `'sepia'`, `'sage'`, `'popart'`). Map onto Material roles: background/surface = paper; surfaceContainerLow = paper-low; surfaceContainer = paper-deep; surfaceContainerHigh and surfaceContainerHighest = paper-deeper; surfaceContainerLowest = field; onBackground/onSurface = ink; surfaceVariant = paper-deep; onSurfaceVariant = ink-soft; outlineVariant = rule; outline = rule-strong; primary = teal; onPrimary = on-teal; primaryContainer = teal-soft; onPrimaryContainer = on-teal-soft; tertiary = gold; error = error. Use `darkColorScheme(...)` for dark looks and `lightColorScheme(...)` for light ones so the unmapped roles get sensible defaults.

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew :shared:testAndroidHostTest --tests "com.mcosta.mybooks.ui.theme.LooksTest"`
Expected: 5 tests pass. If a contrast check fails, the website's own pair is too weak: adjust only that Android role (e.g. onSurfaceVariant one step towards ink) and note it in the commit.

- [ ] **Step 5: Commit**

```bash
git add shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/theme/ shared/src/commonTest/kotlin/com/mcosta/mybooks/ui/theme/LooksTest.kt
git commit -m "Android: the website's looks as Material colour schemes"
```

### Task 2: Remember the look, and show it

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/data/Appearance.kt`
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/theme/Theme.kt` (`MyBooksTheme`)
- Create: `shared/src/androidMain/kotlin/com/mcosta/mybooks/ui/theme/SystemBars.android.kt`, `shared/src/iosMain/kotlin/com/mcosta/mybooks/ui/theme/SystemBars.ios.kt`
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/App.kt:48,55`, `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/settings/SettingsViewModel.kt:75-80`, `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/settings/SettingsScreen.kt:52,89`
- Test: `shared/src/commonTest/kotlin/com/mcosta/mybooks/data/AppearanceTest.kt` (replace its two tests), `androidApp/src/test/kotlin/com/mcosta/mybooks/SystemBarsUiTest.kt`

**Interfaces:**
- Consumes: `Look`, `Look.isDark`, `lookColors` (Task 1).
- Produces:
  - `class Appearance(prefs: Preferences?)` with `val look: StateFlow<Look>` and `fun setLook(look: Look)`; storage key `"appearance.look"` holding `Look.name`. `followWallpaper` / `setFollowWallpaper` are removed.
  - `@Composable fun MyBooksTheme(look: Look = Look.PAPER, content: @Composable () -> Unit)`.
  - `@Composable expect fun SystemBarIcons(dark: Boolean)` — Android sets `WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !dark` (and navigation bars) from the current `Activity`; iOS does nothing.
  - `SettingsViewModel.look: StateFlow<Look>` and `SettingsViewModel.setLook(look: Look)` (replacing `followWallpaper` / `setFollowWallpaper`).

- [ ] **Step 1: Write the failing tests**

`AppearanceTest` (keep its `MemoryPreferences`):

```kotlin
@Test fun paperByDefaultAndTheChoiceIsRemembered() {
    val prefs = MemoryPreferences()
    assertEquals(Look.PAPER, Appearance(prefs).look.value)
    Appearance(prefs).setLook(Look.SEPIA)
    assertEquals(Look.SEPIA, Appearance(prefs).look.value)
    assertEquals("SEPIA", prefs.values["appearance.look"])
}
@Test fun wallpaperSwitchOnBecomesTheWallpaperLook() {
    val prefs = MemoryPreferences().apply { values["appearance.followWallpaper"] = "true" }
    assertEquals(Look.WALLPAPER, Appearance(prefs).look.value)
    val off = MemoryPreferences().apply { values["appearance.followWallpaper"] = "false" }
    assertEquals(Look.PAPER, Appearance(off).look.value)
}
@Test fun aChosenLookWinsOverTheOldSwitch() {
    val prefs = MemoryPreferences().apply { values["appearance.followWallpaper"] = "true"; values["appearance.look"] = "NIGHT" }
    assertEquals(Look.NIGHT, Appearance(prefs).look.value)
}
@Test fun anUnknownStoredLookIsPaper() {
    val prefs = MemoryPreferences().apply { values["appearance.look"] = "CHARTREUSE" }
    assertEquals(Look.PAPER, Appearance(prefs).look.value)
}
@Test fun withoutStorageItStillWorksForTheSession() {
    val appearance = Appearance(null)
    appearance.setLook(Look.NIGHT)
    assertEquals(Look.NIGHT, appearance.look.value)
}
```

`SystemBarsUiTest` (Robolectric, `@Config(sdk = [35])`, `createAndroidComposeRule<ComponentActivity>()`), in light system mode:
- `systemBarIconsFollowTheLookNotThePhone`: set content `MyBooksTheme(Look.NIGHT) { Text("x") }`, then assert `WindowCompat.getInsetsController(activity.window, activity.window.decorView).isAppearanceLightStatusBars == false`; with `Look.SEPIA` it is `true`.
- `wallpaperLookWithoutWallpaperColoursIsPaper`: `@Config(sdk = [30])`, `MyBooksTheme(Look.WALLPAPER) { … read MaterialTheme.colorScheme.background … }` equals `Color(0xFFFBF7F0)`.

- [ ] **Step 2: Run to see them fail**

Run: `./gradlew :shared:testAndroidHostTest --tests "com.mcosta.mybooks.data.AppearanceTest" :androidApp:testDebugUnitTest --tests "com.mcosta.mybooks.SystemBarsUiTest"`
Expected: compilation failures (`look`, `setLook`, `MyBooksTheme(Look)`, `SystemBarIcons` unresolved).

- [ ] **Step 3: Implement**

- `Appearance`: read `"appearance.look"` → `Look.entries.firstOrNull { it.name == stored }`; when absent, `"appearance.followWallpaper" == "true"` → WALLPAPER, else PAPER; when present but unknown → PAPER. `setLook` writes the name.
- `MyBooksTheme(look)`: `systemDark = isSystemInDarkTheme()`; colours = `if (look == Look.WALLPAPER) platformColorScheme(systemDark) ?: lookColors(Look.PAPER, systemDark) else lookColors(look, systemDark)`; call `SystemBarIcons(look.isDark(systemDark))` inside the theme.
- `App.kt`: collect `container.appearance.look` and pass it to `MyBooksTheme(look)`.
- `SettingsViewModel`: replace `followWallpaper` / `setFollowWallpaper` with `val look: StateFlow<Look>` (PAPER when `appearance` is null) and `fun setLook(look: Look)`.
- `SettingsScreen`: until Task 3, the existing switch reads `look == Look.WALLPAPER` and sets `Look.WALLPAPER` (on) or `Look.PAPER` (off).
- Any other `followWallpaper` use (grep it) moves to `look`.

- [ ] **Step 4: Run the tests to see them pass**

Run: the Step 2 command.
Expected: AppearanceTest 5 pass, SystemBarsUiTest 2 pass.

- [ ] **Step 5: Commit**

```bash
git add shared/src androidApp/src/test/kotlin/com/mcosta/mybooks/SystemBarsUiTest.kt
git commit -m "Android: remember the chosen look; status bar icons follow it"
```

### Task 3: The Theme list in Settings

**Files:**
- (SettingsViewModel already has `look` / `setLook` from Task 2)
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/settings/SettingsScreen.kt:52,78-91`
- Modify: `androidApp/src/test/kotlin/com/mcosta/mybooks/ScreenshotTest.kt` (one screenshot per look of Home, for review; not asserted)
- Test: `androidApp/src/test/kotlin/com/mcosta/mybooks/SettingsThemeUiTest.kt`

**Interfaces:**
- Consumes: `SettingsViewModel.look`, `SettingsViewModel.setLook`, `Look`, `lookColors` (Tasks 1–2), `supportsWallpaperColors` (existing `expect val`).
- Produces: nothing later tasks use.

- [ ] **Step 1: Write the failing test** (`SettingsThemeUiTest`, Robolectric `@Config(sdk = [35])`, with `SettingsViewModel(repo, FakeDocuments(), appearance = Appearance(memoryPrefs))` inside `MyBooksTheme(appearance.look.collectAsState().value)`)

- `theThemeListOffersTheLooksAndRemembersTheChoice`:
  - nodes with text "Paper", "Night", "Midnight", "Bordeaux", "Sepia", "Sage", "Pop Art", "My wallpaper's colours" exist, in that top-to-bottom order;
  - "Paper" is selected (`assertIsSelected` on its radio row);
  - click "Night" → `memoryPrefs.values["appearance.look"] == "NIGHT"` and the screen's background colour (read through a test tag on the Scaffold, or `MaterialTheme.colorScheme.background` captured in content) is `Color(0xFF0F1C18)`;
  - "Follow my wallpaper's colours" does not exist.
- `withoutWallpaperColoursThatLookIsNotOffered`: `@Config(sdk = [30])`: "My wallpaper's colours" does not exist; the other seven do.

- [ ] **Step 2: Run to see it fail**

Run: `./gradlew :androidApp:testDebugUnitTest --tests "com.mcosta.mybooks.SettingsThemeUiTest"`
Expected: FAIL (no "Night" node; `appearance` has no list yet).

- [ ] **Step 3: Implement**

- `SettingsScreen`, under "Appearance", replacing the switch: the title "Theme", then one row per `Look.entries` (skipping WALLPAPER when `!supportsWallpaperColors`), each a `Modifier.selectable(selected, role = Role.RadioButton)` row with a `RadioButton`, the label, and a small swatch (paper colour filled, accent colour ring) from `lookColors(look, isSystemInDarkTheme())`; WALLPAPER gets no swatch. The section shows on every phone now (the old `if (supportsWallpaperColors)` wrapper goes).
- `ScreenshotTest`: add `@Test fun looks()` that shoots Home once per look (`"home-look-<name>"`), reusing the existing Home setup.

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew compileCommonMainKotlinMetadata :shared:testAndroidHostTest :androidReader:testDebugUnitTest :androidApp:testDebugUnitTest :androidApp:assembleDebug --continue`, then `./gradlew :androidReader:lintDebug :androidApp:lintDebug`
Expected: all pass, lint clean. Look at `androidApp/build/screenshots/home-look-*.png`: each look reads clearly.

- [ ] **Step 5: Commit**

```bash
git add shared/src androidApp/src/test
git commit -m "Android: a Theme list in Settings with the website's looks"
```
