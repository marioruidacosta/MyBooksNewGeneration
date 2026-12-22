# Website Header in One Row Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The computer header becomes one row: four pages plus a More dropdown, the theme picker moves into the avatar menu, and the brand and avatar grow.

**Architecture:** A new `TopMore` component (disclosure button plus a panel of links) sits inside the existing `Pages` nav in `App.tsx`. `MeButton` gains the theme picker on wide screens by rendering the existing `ThemeSwitch`. Sizes change through a `app-bar--wide` class so the phone header stays as it is.

**Tech Stack:** React + TypeScript, TanStack Router `Link`, Vitest + Testing Library, plain CSS in `web/src/theme.css`.

**Spec:** `docs/superpowers/specs/2026-12-22-web-header-more-design.md`

## Global Constraints

- Phone layout (bottom bar, its More sheet, phone top bar) does not change. Android does not change.
- Main links, in order: Library, Add a book, New in Portugal, Community, then the More button.
- More panel, in order: Challenges, Physical library, Book news, Quotes, Brainshelf, Import, Tidy up.
- Wordmark 26 px (`1.625rem`) and avatar 36 px on the computer; phone keeps 22 px and 32 px.
- The @handle is hidden from 833 px to 1,000 px (`max-width: 62.5rem`) on the computer.
- Links never wrap; the bar is one row at 833 px in every theme.
- Run web checks one at a time, never alongside a Gradle run.

## Review Focus

- A page deeper under a More item (`/physical/abc`, `/brainshelf/board`) must still underline More.
- Clicking More a second time closes the panel; clicking anywhere outside closes it too.
- Escape closes the panel and puts focus back on More.
- Changing the theme from the avatar menu applies at once and is the choice the page reloads with.
- At 833 px with the longest theme font, the bar must not wrap (screenshot check, not a unit test).

---

### Task 1: More dropdown in the computer header

**Files:**
- Create: `web/src/shell/TopMore.tsx`
- Modify: `web/src/App.tsx` (the `!phone` nav in the header, about lines 193–207)
- Modify: `web/src/theme.css` (next to `.app-bar nav` rules)
- Test: `web/src/phoneShell.test.tsx`

**Interfaces:**
- Produces: `export function TopMore(): JSX.Element` — a `<button type="button">More</button>` with `aria-expanded`, `aria-controls`, and `data-current="true"` when the current path is, or is under, one of the panel's paths; the panel is a list of `Link`s labelled `More pages` (`role="list"` inside a `div` with `aria-label="More pages"`), shown only while open.

- [ ] **Step 1: Replace the two wide-header tests in `phoneShell.test.tsx`**

Replace `wideNavHasBrainshelfAfterQuotes` and `aWideScreenKeepsTheTopBarAsItWas` with:

```tsx
it('theWideTopBarHoldsFourPagesAndMore', async () => {
  setPhone(false)
  render(<App createApi={() => api} />)
  const pages = await screen.findByRole('navigation', { name: 'Pages' })
  expect(within(pages).getAllByRole('link').map((a) => a.textContent)).toEqual(['Library', 'Add a book', 'New in Portugal', 'Community'])
  expect(within(pages).getByRole('button', { name: 'More' })).toHaveAttribute('aria-expanded', 'false')
  expect(screen.queryByRole('navigation', { name: 'Main' })).not.toBeInTheDocument()
  expect(screen.getByText(/Ctrl K|⌘ K/)).toBeInTheDocument()
  expect(screen.queryByRole('combobox', { name: 'Theme' })).not.toBeInTheDocument()
})

it('theWideMoreListsChallengesFirstThenThePhonesPages', async () => {
  setPhone(false)
  const user = userEvent.setup({ delay: null })
  render(<App createApi={() => api} />)
  const pages = await screen.findByRole('navigation', { name: 'Pages' })
  await user.click(within(pages).getByRole('button', { name: 'More' }))
  const panel = screen.getByLabelText('More pages')
  expect(within(panel).getAllByRole('link').map((a) => a.textContent)).toEqual([
    'Challenges', 'Physical library', 'Book news', 'Quotes', 'Brainshelf', 'Import', 'Tidy up',
  ])
  expect(within(panel).getByRole('link', { name: 'Brainshelf' }).getAttribute('href')).toBe('/MyBooksNewGeneration/app/brainshelf')
})

it('theWideMoreClosesOnEscapeOnASecondClickOutsideAndWhenAPageIsChosen', async () => {
  setPhone(false)
  const user = userEvent.setup({ delay: null })
  render(<App createApi={() => api} />)
  const pages = await screen.findByRole('navigation', { name: 'Pages' })
  const more = within(pages).getByRole('button', { name: 'More' })
  await user.click(more)
  await user.keyboard('{Escape}')
  expect(screen.queryByLabelText('More pages')).not.toBeInTheDocument()
  expect(more).toHaveFocus()
  await user.click(more)
  await user.click(more)
  expect(screen.queryByLabelText('More pages')).not.toBeInTheDocument()
  await user.click(more)
  await user.click(document.body)
  expect(screen.queryByLabelText('More pages')).not.toBeInTheDocument()
  await user.click(more)
  await user.click(within(screen.getByLabelText('More pages')).getByRole('link', { name: 'Import' }))
  expect(screen.queryByLabelText('More pages')).not.toBeInTheDocument()
  expect(await screen.findByRole('heading', { level: 1, name: /Import/ })).toBeInTheDocument()
  expect(more).toHaveAttribute('data-current', 'true')
  // A page deeper under a More item still marks More.
  await user.click(more)
  await user.click(within(screen.getByLabelText('More pages')).getByRole('link', { name: 'Brainshelf' }))
  await user.click(within(await screen.findByRole('navigation', { name: 'Brainshelf' })).getByRole('link', { name: 'Board' }))
  expect(more).toHaveAttribute('data-current', 'true')
})
```

- [ ] **Step 2: Run them and watch them fail**

Run: `cd web && npx vitest run src/phoneShell.test.tsx`
Expected: the three new tests FAIL (eleven links found, no More button); the rest pass.

- [ ] **Step 3: Implement `TopMore` and use it in `App.tsx`**

- Items as an ordered `const` of `{ to, label }` in the panel order above; `data-current` uses the same "equal or starts with `${to}/`" test as `BottomBar`'s `holdsCurrentPage`.
- Close on: pathname change (effect on `pathname`, as `BottomBar` does), Escape (document `keydown`, then focus the button), `mousedown` outside the component's root element, and a second click on More.
- In `App.tsx` the `!phone` nav keeps `aria-label="Pages"` and holds Library, Add a book, New in Portugal (`/releases`), Community (with `<SuggestionBadge />`), then `<TopMore />`. Remove `{!phone && <ThemeSwitch />}` from the bar (Task 2 puts it in the avatar menu) and add `app-bar--wide` to the header's class when `!phone`.
- CSS: `.app-bar nav a, .top-more > button { white-space: nowrap; }`; the More button styled like the nav links (same colour, size, weight, 2px bottom border, teal when `data-current='true'` or `aria-expanded='true'`); `.top-more { position: relative; }`; the panel absolutely placed under the button (`top: calc(100% + 0.5rem)`, `left: 0`, `z-index: 30`) with the same card look as `.me__card` (paper, rule border, 12px radius, shadow), links as full-width rows at least 40 px tall.

- [ ] **Step 4: Run the file again**

Run: `cd web && npx vitest run src/phoneShell.test.tsx`
Expected: all pass.

- [ ] **Step 5: Commit**

```bash
git add web/src/shell/TopMore.tsx web/src/App.tsx web/src/theme.css web/src/phoneShell.test.tsx
git commit -m "Website header: four pages and a More menu on the computer"
```

### Task 2: Theme picker in the avatar menu; bigger brand and avatar

**Files:**
- Modify: `web/src/shell/MeButton.tsx`
- Modify: `web/src/theme.css`
- Test: `web/src/shell/MeButton.test.tsx`

**Interfaces:**
- Consumes: `ThemeSwitch` from `web/src/ThemeSwitch.tsx` (unchanged), `MeButton({ onSignOut, wide })` (unchanged signature).

- [ ] **Step 1: Add tests to `MeButton.test.tsx`**

```tsx
it('onAWideScreenTheCardHoldsTheThemeAfterTheNameAndBeforeAccount', async () => {
  const user = userEvent.setup({ delay: null })
  render(withAccount(<MeButton onSignOut={() => {}} wide />, profile))
  await user.click(screen.getByRole('button', { name: /account/i }))
  const card = screen.getByRole('dialog', { name: 'Your account' })
  const theme = within(card).getByRole('combobox', { name: 'Theme' })
  const account = within(card).getByRole('button', { name: 'Account' })
  expect(theme.compareDocumentPosition(account) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  await user.selectOptions(theme, 'night')
  expect(document.documentElement.dataset.theme).toBe('night')
  expect(loadTheme()).toBe('night')
})

it('onAWideScreenThePictureIs36pxAndOnAPhone32px', () => {
  const { unmount } = render(withAccount(<MeButton onSignOut={() => {}} wide />, profile))
  expect(screen.getByRole('button', { name: /account/i }).querySelector('.avatar')).toHaveStyle({ width: '36px' })
  unmount()
  render(withAccount(<MeButton onSignOut={() => {}} />, profile))
  expect(screen.getByRole('button', { name: /account/i }).querySelector('.avatar')).toHaveStyle({ width: '32px' })
})

it('onAPhoneTheCardHasNoTheme', async () => {
  const user = userEvent.setup({ delay: null })
  render(withAccount(<MeButton onSignOut={() => {}} />, profile))
  await user.click(screen.getByRole('button', { name: /account/i }))
  expect(within(screen.getByRole('dialog', { name: 'Your account' })).queryByRole('combobox', { name: 'Theme' })).not.toBeInTheDocument()
})
```

Match the button name, the avatar's selector and how `applyTheme` marks the page to what the existing tests and `Avatar`/`appearance` already use; the assertions above state the intent.

- [ ] **Step 2: Run and watch them fail**

Run: `cd web && npx vitest run src/shell/MeButton.test.tsx`
Expected: the three new tests FAIL.

- [ ] **Step 3: Implement**

- `MeButton`: `Avatar` size `wide ? 36 : 32`; when `wide`, render a labelled row `Theme` with `<ThemeSwitch />` between `.me__who` and Account.
- CSS: `.app-bar--wide .wordmark { font-size: 1.625rem; }`; `.app-bar--wide .brand img { width: 36px; height: 36px; }`; `@media (max-width: 62.5rem) { .app-bar--wide .me__handle { display: none; } }`; a `.me__theme` row (label left, select right, full width).

- [ ] **Step 4: Run the web gate**

Run: `cd web && npx vitest run src/shell src/phoneShell.test.tsx src/appearance.test.tsx && npx tsc -b && npx eslint .`
Expected: all pass; tsc 0; eslint 0 errors.

- [ ] **Step 5: Screenshots**

Every theme (classic, classic-light, classic-dark, paper, night, sepia, ink, ocean) at 900, 1280 and 1920 px: the bar, the More panel open, the avatar menu open. Expected: one row everywhere, nothing clipped.

- [ ] **Step 6: Commit**

```bash
git add web/src/shell/MeButton.tsx web/src/shell/MeButton.test.tsx web/src/theme.css
git commit -m "Website header: theme in the avatar menu, bigger name and picture"
```

## Final checks

- Run: `cd web && npx vitest run` — Expected: all pass (known timing flakes QuoteList and phoneShell may need one rerun).
- Run: `cd web && npm run check:reproducible` — Expected: "Identical".
