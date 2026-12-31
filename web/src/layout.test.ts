import { describe, expect, it } from 'vitest'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'

const read = (file: string) => readFileSync(resolve(process.cwd(), file), 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
const theme = read('src/theme.css')
const looks = read('src/looks.css')
const arcade = read('src/brainshelf/arcade/arcade.css')

/** What the rule of exactly this selector says, wherever it stands in the file (its last one wins). */
const rule = (css: string, selector: string) => {
  const found = [...css.matchAll(/([^{}]+)\{([^{}]*)\}/g)].filter((m) => m[1].trim() === selector).map((m) => m[2])
  expect(found.length, selector).toBeGreaterThan(0)
  return found.join(';')
}

/** Guards of the theme audit of 2026-12-28: each of these was wrong in some look. */
describe('where things stand', () => {
  it('paperbacksDetailsStartUnderTheWayBack', () => {
    // The slider was drawn up behind the button, and its words pushed down again by a fixed measure.
    expect(looks).not.toMatch(/\[data-theme='paperback'\] \.cover-slider \{[^}]*margin-top: -/)
    expect(looks).not.toMatch(/\[data-theme='paperback'\] \.cover-slider__panel:not\(:first-child\) \{[^}]*padding-top/)
  })

  it('noLookMovesTheCoverTheTitleOrTheAuthorOffTheMiddle', () => {
    // On a phone the base centres them all; Paperback put the cover right and the title left, Card Catalogue one beside the other.
    for (const [, selector, body] of looks.matchAll(/([^{}]+)\{([^{}]*)\}/g)) {
      if (!/\.cover-slider|\.book-hero(__text|__author|__state| h1)/.test(selector)) continue
      expect(body, selector).not.toMatch(/text-align: (left|start|right)|justify-content: (flex-|space-)|display: contents|grid-(row|column)/)
    }
  })

  it('theScannersSwitchIsOneSwitchAndItsButtonsShowOverTheBlackPicture', () => {
    // ISBN | Cover were two rounded boxes side by side; the black buttons of Paperback and Ink vanished on the camera's black.
    expect(theme).not.toMatch(/\.scan-mode button/)
    expect(looks).toMatch(/:is\(\[data-theme='paperback'\], \[data-theme='ink'\]\) \.scan-stage \.primary \{[^}]*border-color: #ffffff/)
  })

  it('noLineDividesReadingNowFromUpNext', () => {
    // Classic drew a thick one under the covers; Android has none.
    expect(rule(theme, '.shelf-row')).not.toMatch(/border/)
    expect(looks).not.toMatch(/\.shelf-row \{[^}]*border-bottom/)
  })

  it('everyTitleOnTheReadingShelfTakesTwoLines', () => {
    // A title of one line pulled the bar and the percentage under it up, out of line with the other books'.
    const title = rule(theme, '.shelf-title')
    expect(title).toMatch(/line-height: 1\.3;/)
    expect(title).toMatch(/min-height: 2\.6em/)
    expect(title).toMatch(/-webkit-line-clamp: 2/)
    expect(looks).not.toMatch(/\.shelf-title \{[^}]*(line-height|min-height)/)
  })

  it('theWordsUnderTheBarStandCloseToIt', () => {
    // On a phone they stood in the middle of the tall place for a finger, 20 px under the bar.
    expect(rule(theme, 'button.shelf-meta')).toMatch(/margin: -0\.25rem 0 0 -0\.25rem/)
    const coarse = theme.slice(theme.indexOf('@media (pointer: coarse)'))
    expect(rule(coarse, 'button.shelf-meta')).toMatch(/min-height: 0/)
    // The finger's place is over the bar and under the words instead, 44 px in all.
    expect(rule(coarse, 'button.shelf-meta::after')).toMatch(/inset: -0\.5625rem 0 -0\.8125rem/)
  })

  it('justStartedAndItsPencilStayOnOneLine', () => {
    expect(rule(theme, 'button.shelf-meta')).toMatch(/white-space: nowrap/)
    // Card Catalogue's typewriter letters are wide: one size smaller here, or the pencil stands past the cover.
    expect(looks).toMatch(/\[data-theme='catalogue'\] \.shelf-meta \{ font-family: var\(--typed\); font-size: 0\.75rem; \}/)
    // Not also in the list of the other typed facts, which would win.
    expect(looks).not.toMatch(/\[data-theme='catalogue'\] :is\([^{]*\.shelf-meta[^{]*\{[^}]*font-size/)
  })

  it('aBooksPageAndTheNewBooksWindowNeverGrowWiderThanTheScreen', () => {
    for (const grid of ['.book-main', '.edit-book', '.author-panel', '.cover-author']) {
      expect(rule(theme, grid), grid).toMatch(/grid-template-columns: minmax\(0, 1fr\)|min-width: 0/)
    }
    expect(rule(theme, '.book-main')).toContain('grid-template-columns: minmax(0, 1fr)')
  })

  it('theWindowsAuthorDoesNotMoveTheBookPagesAuthor', () => {
    // Both were called .author-panel; the window's room above pushed the slider's off its middle.
    expect(rule(theme, '.author-panel')).toContain('margin: 1rem 0 0')
    expect(rule(theme, '.cover-author')).not.toContain('margin')
    expect(read('src/book/CoverSlider.tsx')).not.toContain('author-panel')
  })

  it('statusAndScoreStandOnOneLineAndSoDoAQuotesFields', () => {
    expect(rule(theme, '.book-hero__state')).toContain('align-items: flex-start')
    expect(rule(theme, '.quote')).toContain('align-items: start')
  })

  it('aButtonOfWordsAloneStartsWhereTheTextAboveItDoes', () => {
    const flush = theme.match(/:is\(([^{}]*)\) \{ margin-inline-start: calc\(-0\.9rem - 1px\); \}/)?.[1] ?? ''
    for (const button of ['.feed-review button.quiet', '.edit-book__bar > button.quiet', '.feed-book__suggest', '.notice-row__actions', '.physical-back', '.community-join__leave']) {
      expect(flush, button).toContain(button)
    }
  })

  it('aButtonOfWordsAloneAtTheRightEndsWhereTheCardBelowItDoes', () => {
    const flush = theme.match(/:is\(([^{}]*)\) \{ margin-inline-end: calc\(-0\.9rem - 1px\); \}/)?.[1] ?? ''
    for (const button of ['.physical-room__head > button.quiet', '.notifications-page__head > button.quiet', '.feed-report', '.challenge-list li > button.quiet']) {
      expect(flush, button).toContain(button)
    }
  })

  it('dismissHasALineOfItsOwnUnderToReadAndToBuy', () => {
    expect(rule(theme, '.feed-book__add > button.quiet:last-child:not(:first-child)')).toContain('grid-column: 1 / -1')
  })

  it('aNotificationsButtonsStartUnderItsWords', () => {
    // The row's own room, the picture, the room after it: 0.75rem + 48px + 0.75rem.
    expect(rule(theme, '.notice-row__actions')).toContain('calc(48px + 1.5rem)')
  })

  it('aHeadingDoesNotTouchWhatStandsAboveIt', () => {
    expect(rule(theme, '.import-page section + section')).toContain('margin-top')
    expect(rule(theme, '.paste-isbns > button')).toContain('margin-top')
  })

  it('coversFillAPhonesWidth', () => {
    expect(rule(theme, '.cover-card')).not.toMatch(/width: 7\.5rem/)
    expect(rule(theme, '.cover-card__cover')).toContain('aspect-ratio: 2 / 3')
    expect(rule(theme, '.year-covers')).toContain('repeat(auto-fill, minmax(min(4.5rem, calc((100% - 2.25rem) / 4)), 1fr))')
    // Three in a row on the narrowest phone too, as in the app.
    expect(theme).toContain('.cover-grid { grid-template-columns: repeat(auto-fill, minmax(min(6rem, calc((100% - 2rem) / 3)), 1fr))')
  })

  it('aDrawnCoversTypeShrinksForItsLongestWordInEveryLook', () => {
    expect(rule(theme, '.generated-cover__title')).toMatch(/font-size: min\([^;]*var\(--longest/)
    // A look sets the size and the room; a font-size of its own would leave the longest word out.
    for (const css of [theme, looks]) {
      for (const [, selector, body] of css.matchAll(/([^{}]+)\{([^{}]*)\}/g)) {
        if (selector.includes('.generated-cover__title') && !/^\s*\.generated-cover__title\s*$/.test(selector)) expect(body, selector).not.toContain('font-size')
      }
    }
  })
})

describe('what can be read', () => {
  it('theSearchWindowWritesInItsOwnInkNotInTheTopBars', () => {
    expect(rule(looks, ":root:not([data-theme^='classic']) .jump-box")).toContain('color: var(--ink)')
  })

  it('anUnreadNotificationsPictureStandsOutFromItsRow', () => {
    expect(theme).toContain('.notice-row--unread :is(.notice-row__icon, .avatar--letter) { background: var(--paper-low); color: var(--ink); }')
  })

  it('whatStandsOnTheChosenTintTakesItsInk', () => {
    expect(rule(theme, '.club-details__mine button')).toMatch(/color: inherit; border-color: currentColor/)
    expect(theme).toMatch(/\.club-details__mine button:hover:not\(:disabled\) \{[^}]*background: color-mix\(in srgb, currentColor/)
  })

  it('paperbacksPageBandKeepsItsColoursUnderAFinger', () => {
    // A phone keeps the button it tapped hovered: the paper's hover left white on white.
    expect(looks).toMatch(/\[data-theme='paperback'\] \.review-page__head button:hover:not\(:disabled\) \{ background: rgb\(0 0 0 \/ 0\.\d+\)/)
  })

  it('theArcadeHasAnInkForItsChosenTint', () => {
    // Without one the app's own look decided it: dark letters on dark violet in the light ones.
    expect(rule(arcade, '.brainshelf.bs-arcade')).toMatch(/--on-teal-soft: #ffffff/)
  })

  it('inksDashedButtonsStayOutOfTheArcade', () => {
    expect(looks).toMatch(/\[data-theme='ink'\] button:disabled:not\(\.bs-arcade \*\) \{/)
  })

  it('theArcadesQuoteCardIsDarkEnoughForItsWhiteWordsEverywhere', () => {
    const light = (hex: string) => {
      const [r, g, b] = [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255).map((c) => (c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4))
      return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }
    const blues = rule(arcade, ".brainshelf.bs-arcade [style*='--c']").match(/--bs-quote-bg: ([^;]*)/)?.[1].match(/#[0-9a-f]{6}/g) ?? []
    expect(blues.length).toBeGreaterThan(2)
    for (const blue of blues) expect(1.05 / (light(blue) + 0.05), blue).toBeGreaterThanOrEqual(4.5)
  })

  it('theBridgesStarsAreTheTilesInkInEveryTheme', () => {
    expect(rule(arcade, '.brainshelf.bs-themed .bs-tile .bs-star--on')).toContain('color: var(--bs-tile-ink)')
  })

  it('namesInListsWearTheThemesTypeface', () => {
    expect(theme).toMatch(/\.place-row__book strong[^{]*\{[^}]*font-family: var\(--serif\)/)
  })
})
