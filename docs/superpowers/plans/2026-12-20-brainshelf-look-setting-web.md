# Brainshelf look setting (website) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a "Brainshelf look" setting to the website (Arcade by default, or Follow app theme) and the bold "Follow app theme" look.

**Architecture:** The setting is a small `localStorage` value with a change event and a React hook, shown as a labelled select next to the theme picker. The Brainshelf root gets `bs-look` plus `bs-arcade` or `bs-themed`. `arcade.css` keeps one set of structural rules on `.brainshelf.bs-look`, which only read colour tokens. `.bs-arcade` fills those tokens with the fixed dark palette; `.bs-themed` leaves Libravio's theme tokens alone and fills only the arcade-only slots.

**Tech Stack:** React 19, TanStack Router, Vitest + Testing Library, plain CSS custom properties.

**Spec:** `docs/superpowers/specs/2026-12-20-brainshelf-look-setting-and-android-design.md` (website part only: Goals 1, The setting, The "Follow app theme" look, Testing/Website).

## Global Constraints

- Storage key `mybooks.brainshelfLook`, values `arcade` and `theme`; missing, unknown or unreadable means `arcade`.
- Label "Brainshelf look"; choices "Arcade" (description "Always dark") and "Follow app theme". Default Arcade.
- Takes effect at once, without a reload, including in other open tabs.
- Placement: next to the theme picker, in both places it appears (desktop top bar `App.tsx`, phone menu `shell/BottomBar.tsx`).
- Game colours unchanged: Secret Rule `#1fb59a`, Glyph `#9b5de5`, Bridge `#ff9f1c`, First Line `#4f8cff`, Shelf Order `#43aa8b`, Books Quiz `#f15bb5`. Right `#1fb59a`, wrong `#e5484d`.
- Follow look: tiles are solid game-colour gradients with text `#1a1033`, a light icon square, a 3D shadow in a darker shade of the game colour.
- Follow look: page = theme paper with a faint accent radial tint; cards = theme surfaces with rule border; text = ink and soft ink; accent and on-accent for Continue, the next-tile outline, the active tab and input focus; gold for points, stars, the bar and the power-ups.
- Every text WCAG AA in all eight themes (`classic` in light and dark system mode, `classic-light`, `classic-dark`, `paper` in light and dark, `night`, `sepia`, `ink`, `ocean`) in both looks.
- Arcade must look as it does today. Motion is identical in both looks. Libravio's header and bottom bar are untouched.
- LF line endings; eslint stays at the 24-warning baseline.

## Review Focus

1. Stored value garbage or `localStorage` throwing (private mode): the look is Arcade and nothing crashes; choosing still switches the page. Covered by tests in Task 1.
2. Switching look while a game is open (quiz clock running, Glyph slots half filled): only the colours change; the game keeps its state, with no remount. Covered by a test in Task 2.
3. Classic and Paper follow the system's dark mode: the Follow look must follow it too. Covered by the contrast run in Task 3, which runs both colour schemes for those two themes.
4. Text on gold in light themes: the theme gold is dark (`#9a7400`, `#8c6d00`), so `#1a1033` fails on it. The power-up text uses `--bs-on-gold`. Covered by the contrast run in Task 3.
5. The setting changed in another tab: an open Brainshelf tab follows it through the `storage` event. Covered by a test in Task 1.

---

### Task 1: The setting

**Files:**
- Modify: `web/src/appearance.ts`
- Create: `web/src/useBrainshelfLook.ts`
- Create: `web/src/BrainshelfLookSwitch.tsx`
- Modify: `web/src/App.tsx` (line 210, next to `<ThemeSwitch />`)
- Modify: `web/src/shell/BottomBar.tsx` (line 166, next to `<ThemeSwitch />`)
- Modify: `web/src/theme.css` (only if the label needs layout next to `.theme-switch`)
- Test: `web/src/appearance.test.tsx`

**Interfaces:**
- Produces, in `appearance.ts`:
  - `type BrainshelfLook = 'arcade' | 'theme'`
  - `const BRAINSHELF_LOOK_KEY = 'mybooks.brainshelfLook'`
  - `const BRAINSHELF_LOOK_EVENT = 'mybooks:brainshelf-look'`
  - `loadBrainshelfLook(): BrainshelfLook`
  - `chooseBrainshelfLook(look: BrainshelfLook): void`
- Produces, in `useBrainshelfLook.ts`: `useBrainshelfLook(): BrainshelfLook` (a hook in its own file keeps react-refresh lint quiet).
- Produces, in `BrainshelfLookSwitch.tsx`: `BrainshelfLookSwitch()`.

- [ ] **Step 1: Write the failing tests** in `appearance.test.tsx`. Add `BRAINSHELF_LOOK_KEY` to the `beforeEach` clear; it already clears all of `localStorage`.

```tsx
describe('brainshelf look', () => {
  it('arcadeIsTheDefault', () => {
    expect(loadBrainshelfLook()).toBe('arcade')
  })
  it('aChosenLookIsRememberedAndAnUnknownOneIsArcade', () => {
    chooseBrainshelfLook('theme')
    expect(window.localStorage.getItem(BRAINSHELF_LOOK_KEY)).toBe('theme')
    expect(loadBrainshelfLook()).toBe('theme')
    window.localStorage.setItem(BRAINSHELF_LOOK_KEY, 'neon')
    expect(loadBrainshelfLook()).toBe('arcade')
  })
  it('unreadableStorageMeansArcadeAndChoosingStillTellsThePage', () => {
    const get = vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => { throw new Error('denied') })
    const set = vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new Error('denied') })
    const heard = vi.fn()
    window.addEventListener(BRAINSHELF_LOOK_EVENT, heard)
    expect(loadBrainshelfLook()).toBe('arcade')
    expect(() => chooseBrainshelfLook('theme')).not.toThrow()
    expect(heard).toHaveBeenCalledTimes(1)
    window.removeEventListener(BRAINSHELF_LOOK_EVENT, heard)
    get.mockRestore(); set.mockRestore()
  })
  it('theSwitchShowsArcadeFirstAndKeepsTheChoice', async () => {
    render(<BrainshelfLookSwitch />)
    const select = screen.getByRole('combobox', { name: 'Brainshelf look' })
    expect(select).toHaveValue('arcade')
    expect(screen.getByRole('option', { name: 'Arcade (always dark)' })).toBeInTheDocument()
    await userEvent.selectOptions(select, 'theme')
    expect(screen.getByRole('option', { name: 'Follow app theme' })).toBeInTheDocument()
    expect(loadBrainshelfLook()).toBe('theme')
  })
  it('theHookFollowsAChoiceHereAndInAnotherTab', () => {
    const { result } = renderHook(() => useBrainshelfLook())
    expect(result.current).toBe('arcade')
    act(() => chooseBrainshelfLook('theme'))
    expect(result.current).toBe('theme')
    act(() => {
      window.localStorage.setItem(BRAINSHELF_LOOK_KEY, 'arcade')
      window.dispatchEvent(new StorageEvent('storage', { key: BRAINSHELF_LOOK_KEY }))
    })
    expect(result.current).toBe('arcade')
  })
})
```

- [ ] **Step 2: Run the tests and watch them fail**

Run: `cd web && npx vitest run src/appearance.test.tsx`
Expected: FAIL. The imports `loadBrainshelfLook`, `BrainshelfLookSwitch` and `useBrainshelfLook` do not exist.

- [ ] **Step 3: Implement**
  - In `appearance.ts`, `loadBrainshelfLook` reads the key inside try/catch and returns `'theme'` only for exactly `'theme'`.
  - In `appearance.ts`, `chooseBrainshelfLook` stores the look inside try/catch, then always calls `window.dispatchEvent(new Event(BRAINSHELF_LOOK_EVENT))`.
  - `useBrainshelfLook` uses `useSyncExternalStore`. It subscribes to `BRAINSHELF_LOOK_EVENT` and to `storage`, and reads with `loadBrainshelfLook`.
  - `BrainshelfLookSwitch` follows the `ThemeSwitch` pattern. Render a `<label className="look-switch">Brainshelf look <select className="theme-switch">…</select></label>`, with options `arcade` "Arcade (always dark)" and `theme` "Follow app theme". Its value comes from `useBrainshelfLook()`, not local state.
  - Put `<BrainshelfLookSwitch />` right after `<ThemeSwitch />` in `App.tsx` (inside the same `!phone` condition) and in `BottomBar.tsx`.

- [ ] **Step 4: Run the tests and watch them pass**

Run: `cd web && npx vitest run src/appearance.test.tsx src/shell`
Expected: PASS. Existing ThemeSwitch and BottomBar tests are still green.

- [ ] **Step 5: Commit**

```bash
git add web/src/appearance.ts web/src/appearance.test.tsx web/src/useBrainshelfLook.ts web/src/BrainshelfLookSwitch.tsx web/src/App.tsx web/src/shell/BottomBar.tsx
git commit -m "Brainshelf look setting: Arcade or follow the app theme"
```

### Task 2: The Follow look

**Files:**
- Modify: `web/src/brainshelf/BrainshelfLayout.tsx` (line 23, root class)
- Modify: `web/src/brainshelf/arcade/arcade.css`
- Create: `web/src/brainshelf/arcade/arcade.css.test.ts` (same reading pattern as `brainshelf/brainshelf.css.test.ts`)
- Create: `web/src/brainshelf/BrainshelfLayout.test.tsx` (uses `renderAt` from `brainshelf/test-render.tsx` and the fakes from `test-fakes.ts`)

**Interfaces:**
- Consumes: `useBrainshelfLook()` and `chooseBrainshelfLook()` from Task 1.
- Produces: the root class `brainshelf bs-look bs-arcade|bs-themed` (plus `bs-motion`). Task 3's screenshots use the Follow look by setting `mybooks.brainshelfLook=theme`.

**The CSS model** (decided here; the implementer moves the rules):
- **Structural rules:** every rule now on `.brainshelf.bs-arcade X` (except the palette block) moves to `.brainshelf.bs-look X`. Rules already on `.brainshelf X` stay. No structural rule keeps a literal colour, except black shadows `rgb(0 0 0 / …)`.
- **Literal white overlays** map to Libravio token names, which arcade overrides:

| Use | Token |
|---|---|
| Card backgrounds at `0.08`/`0.1` | `--card` |
| Pills, ghost buttons, bar track, steps, tabs at `0.12`/`0.15` | `--paper-deep` |
| Borders at `0.12`/`0.14`/`0.2` | `--rule` |
| Borders at `0.22`/`0.25`/`0.3`, the dashed slot, the timer track | `--rule-strong` |
| The empty star at `0.2` | `--rule-strong` |
| The board's own row `#2e2468` | `--teal-soft` |

- **Accent and gold** split by meaning:
  - Accent (`--teal` / `--on-teal`): Continue `.bs-b3--gold`, `.bs-b3--gold-plain`, `.bs-tile--next` outline, the active `.bs-nav` and `.tabs` mark, `.field:focus`.
  - Gold (`--gold` with `--bs-on-gold`, shadow `--gold-deep`): `.bs-power`, the stars, the bar fill, the points.
  - In Arcade both are `#ffd23f` with `#1a1033`, so Arcade looks the same.

- **Palette blocks:** the only places a literal colour may appear.
  - **Shared** `.brainshelf.bs-look { … }`: game colours and containers, right and wrong with their deeps, `--on-accent: #1a1033` (ink on game colours), `--bs-word: #ffffff` (the Glyph word chips and the white answer badge on right/wrong).
  - **Arcade** `.brainshelf.bs-arcade { … }`, which overrides these Libravio tokens:
    - `--paper: #17123a`, `--paper-low: #201a4d`;
    - `--paper-deep: rgb(255 255 255 / 0.12)`, `--card: rgb(255 255 255 / 0.08)`;
    - `--ink: #ffffff`, `--ink-soft: rgb(255 255 255 / 0.74)`;
    - `--rule: rgb(255 255 255 / 0.14)`, `--rule-strong: rgb(255 255 255 / 0.25)`;
    - `--teal: #ffd23f`, `--on-teal: #1a1033`, `--teal-soft: #2e2468`;
    - `--gold: #ffd23f`, `--error: #ff8a8f`.
  - **Arcade-only slots** in that same block:

| Slot | Arcade | Follow (`.brainshelf.bs-themed`) |
|---|---|---|
| `--bs-bg` | today's purple radial | `radial-gradient(120% 70% at 50% 0%, color-mix(in srgb, var(--teal) 12%, var(--paper)) 0%, var(--paper) 60%)` |
| `--bs-dialog` | `#241b52` | `var(--paper-low)` |
| `--bs-on-gold` | `#1a1033` | `#000000` |
| `--gold-deep` | `#b8890b` | `color-mix(in srgb, var(--gold) 60%, black)` |
| `--bs-frame-tint` | `color-mix(in srgb, var(--g1) 70%, transparent)` | `color-mix(in srgb, var(--c) 14%, transparent)` |
| `--bs-tile-bg` | `linear-gradient(160deg, color-mix(in srgb, var(--c) 35%, var(--g1)), var(--g1))` | `linear-gradient(160deg, color-mix(in srgb, var(--c) 78%, white), var(--c))` |
| `--bs-tile-ink` | `#ffffff` | `#1a1033` |
| `--bs-tile-shadow` | `rgb(0 0 0 / 0.35)` | `color-mix(in srgb, var(--c) 55%, black)` |
| `--bs-text-shadow` | `0 1px 2px rgb(0 0 0 / 0.45)` | `none` |
| `--bs-tile-icon` | `var(--c)` | `color-mix(in srgb, white 70%, var(--c))` (the light icon square) |

  - **Follow block:** `.bs-themed` sets only those ten slots and none of the Libravio tokens, so the theme's own values show through.
  - **Where the slots go:**
    - the tiles, the First Line quote card and the Bridge chain links use `--bs-tile-bg`, `--bs-tile-ink`, `--bs-tile-shadow` and `--bs-text-shadow`, and the tile icon square uses `--bs-tile-icon`;
    - `.bs-frame` uses `--bs-frame-tint`;
    - the root background uses `--bs-bg`.

- [ ] **Step 1: Write the failing tests**

`arcade.css.test.ts` (reads `src/brainshelf/arcade/arcade.css` as text):

```ts
it('onlyThePaletteBlocksHoldLiteralColours', () => {
  const outside = css.replace(/\.brainshelf\.(bs-look|bs-arcade|bs-themed)\s*\{[^}]*\}/g, '')
  expect(outside.match(/#[0-9a-fA-F]{3,8}\b|rgb\(255 255 255[^)]*\)/g) ?? []).toEqual([])
})
it('theFollowLookFillsEverySlotArcadeFills', () => {
  const slots = (block: string) => [...(css.match(new RegExp(`\\.brainshelf\\.${block}\\s*\\{([^}]*)\\}`))?.[1] ?? '').matchAll(/(--bs-[a-z-]+|--gold-deep)\s*:/g)].map((m) => m[1]).sort()
  expect(slots('bs-themed')).toEqual(slots('bs-arcade'))
  expect(slots('bs-themed')).toHaveLength(10)
})
```

`BrainshelfLayout.test.tsx`:

```tsx
it('theRootIsArcadeByDefault', async () => {
  const { container } = renderAt('', { play: fakePlay() })
  const root = await waitFor(() => container.querySelector('.brainshelf')!)
  expect(root).toHaveClass('bs-look', 'bs-arcade')
  expect(root).not.toHaveClass('bs-themed')
})
it('choosingFollowSwitchesTheOpenGameWithoutLosingIt', async () => {
  // A Glyph game with one word placed: the root swaps class, the same nodes stay, the placed word is still there.
  const { container } = renderAt('/play/2026-12-14/glyph', { play: fakePlay(/* glyph puzzle */) })
  // place a word (as GlyphScreen.test.tsx does), then:
  const root = container.querySelector('.brainshelf')!
  act(() => chooseBrainshelfLook('theme'))
  expect(container.querySelector('.brainshelf')).toBe(root)
  expect(root).toHaveClass('bs-look', 'bs-themed')
  expect(root).not.toHaveClass('bs-arcade')
  // assert the placed word is still in its slot
})
```

The implementer uses the existing Glyph test's fake puzzle and its placing steps.

- [ ] **Step 2: Run the tests and watch them fail**

Run: `cd web && npx vitest run src/brainshelf/arcade/arcade.css.test.ts src/brainshelf/BrainshelfLayout.test.tsx`
Expected: FAIL.
- The literal list is not empty: about 31 hits.
- The themed slot list is empty.
- The root has no `bs-look` class.

- [ ] **Step 3: Implement**
  - In `BrainshelfLayout.tsx`, build the class from `useBrainshelfLook()`: `brainshelf bs-look ${look === 'theme' ? 'bs-themed' : 'bs-arcade'}`, plus ` bs-motion` as today.
  - In `arcade.css`, apply the CSS model above.

- [ ] **Step 4: Run the tests and watch them pass**

Run: `cd web && npx vitest run src/brainshelf`
Expected: PASS. All existing Brainshelf tests are still green; they assert classes and text, not colours.

- [ ] **Step 5: Commit**

```bash
git add web/src/brainshelf/BrainshelfLayout.tsx web/src/brainshelf/BrainshelfLayout.test.tsx web/src/brainshelf/arcade/arcade.css web/src/brainshelf/arcade/arcade.css.test.ts
git commit -m "Brainshelf: Follow app theme look through colour slots"
```

### Task 3: Screenshots, contrast, gate

**Files:**
- Modify (local only, untracked): `web/src/preview.tsx`. Add a `look` query parameter that sets `mybooks.brainshelfLook` before rendering.
- Modify: `web/src/brainshelf/arcade/arcade.css`, only for fixes the checks below find.

**Interfaces:**
- Consumes: the root classes from Task 2 and the key from Task 1.

- [ ] **Step 1: Arcade unchanged.** Take Today, Glyph, the quiz with a question open, and Finish in `night` and `paper` with `look=arcade`, at 390 px. Compare them by eye with the same screens on the live site (it runs `main`).
  Expected: no visible difference, except border alphas within ±0.08.

- [ ] **Step 2: Contrast run.** Run a browser script on the preview at `look=theme` for each of the 8 themes. Add the dark colour scheme for `classic` and `paper` (`emulateMedia({ colorScheme: 'dark' })`); that makes 10 runs. Add one run at `look=arcade`.
  - Resolve each token through a probe element (`probe.style.color = 'var(--x)'`, then read the computed `color`). Composite translucent values over the resolved `--paper`, and compute the WCAG ratio.
  - Pairs, each ≥ 4.5:
    - `--ink` on `--paper`, `--ink` on `--card`, `--ink-soft` on `--card`, `--ink` on `--paper-deep`;
    - `--on-teal` on `--teal`;
    - `--bs-on-gold` on `--gold`;
    - `--error` on `--paper`;
    - `--bs-tile-ink` on each of the 6 game colours, and on each mixed 78% with white.
  - Pairs, each ≥ 3: `--gold` on `--paper` (stars, the bar), and `--teal` on `--paper` (the next-tile outline).
  - Expected: no pair below its bar. For a failure, add an override on `.brainshelf.bs-themed` scoped to that theme in `arcade.css`. Cover `[data-theme=…]`, plus the `prefers-color-scheme` media query for classic and paper. Then rerun only the failing run.

- [ ] **Step 3: Follow screenshots.** Take Today, a game (Glyph), the quiz with a question open, and Finish, at 390 px and 360 px, in all 8 themes at `look=theme`. Add the desktop top bar at 1280 px with both selects.
  - For each one, `document.documentElement.scrollWidth <= innerWidth`.
  - Expected: no horizontal scroll.
  - Expected: solid game-colour tiles with dark text.
  - Expected: Libravio's header and bottom bar are the same as with `look=arcade`.
  - Expected: the desktop top bar does not wrap at 1280 px.
  - Show the owner one light and one dark theme.

- [ ] **Step 4: Gate**

Run: `bash C:/Users/mcosta/AppData/Local/Temp/claude/8d1a98b91f2200c7/3f570169-0aba-437b-96fb-2fcc44ff17c7/scratchpad/webgate.sh`
Expected: `WEB GATE OK`, eslint 24 warnings, all vitest green.

- [ ] **Step 5: Commit fixes, if any**

```bash
git add web/src/brainshelf/arcade/arcade.css
git commit -m "Brainshelf Follow look: contrast fixes per theme"
```
