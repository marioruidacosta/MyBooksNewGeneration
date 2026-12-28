import { describe, expect, it } from 'vitest'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { THEMES } from './appearance'

const read = (file: string) => readFileSync(resolve(process.cwd(), file), 'utf8')
const css = read('src/looks.css')

const channels = (hex: string) => [1, 3, 5].map((i) => {
  const c = parseInt(hex.slice(i, i + 2), 16) / 255
  return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4
})
const luminance = (hex: string) => {
  const [r, g, b] = channels(hex)
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}
const contrast = (a: string, b: string) => {
  const [hi, lo] = [luminance(a), luminance(b)].sort((x, y) => y - x)
  return (hi + 0.05) / (lo + 0.05)
}

/** How different two colours look: the distance between them in OKLab, times 100 (about 2 is just noticeable). */
const distance = (a: string, b: string) => {
  const lab = (hex: string) => {
    const [r, g, bl] = channels(hex)
    const l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * bl)
    const m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * bl)
    const s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * bl)
    return [
      0.2104542553 * l + 0.793617785 * m - 0.0040720468 * s,
      1.9779984951 * l - 2.428592205 * m + 0.4505937099 * s,
      0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s,
    ]
  }
  const [p, q] = [lab(a), lab(b)]
  return 100 * Math.hypot(p[0] - q[0], p[1] - q[1], p[2] - q[2])
}

/** The colours of the block that starts at [opener]. */
function tokens(opener: string): Record<string, string> {
  const start = css.indexOf(opener)
  expect(start, opener).toBeGreaterThanOrEqual(0)
  const block = css.slice(css.indexOf('{', start + opener.length - 1) + 1, css.indexOf('}', start))
  return Object.fromEntries([...block.matchAll(/(--[\w-]+):\s*(#[0-9a-f]{6})/gi)].map((m) => [m[1], m[2]]))
}

const light = tokens(":root[data-theme='libravio'] {")
const looks: Record<string, Record<string, string>> = {
  libravio: light,
  'libravio dark': { ...light, ...tokens("@media (prefers-color-scheme: dark) {\n  :root[data-theme='libravio'] {") },
  'reading-room': tokens(":root[data-theme='reading-room'] {"),
  azulejo: tokens(":root[data-theme='azulejo'] {"),
  catalogue: tokens(":root[data-theme='catalogue'] {"),
  paperback: tokens(":root[data-theme='paperback'] {"),
  ink: tokens(":root[data-theme='ink'] {"),
}

describe('the six looks', () => {
  it('everyLookOfferedHasItsColours', () => {
    const offered = THEMES.map((t) => t.id).filter((id) => !id.startsWith('classic'))
    expect(offered).toEqual(Object.keys(looks).filter((k) => k !== 'libravio dark'))
  })

  it.each(Object.entries(looks))('%s is readable', (_name, t) => {
    for (const bg of ['--paper', '--paper-low', '--paper-deep', '--field']) {
      expect(contrast(t['--ink'], t[bg]), `ink on ${bg}`).toBeGreaterThanOrEqual(7)
      expect(contrast(t['--ink-soft'], t[bg]), `soft ink on ${bg}`).toBeGreaterThanOrEqual(4.5)
      expect(contrast(t['--error'], t[bg]), `error on ${bg}`).toBeGreaterThanOrEqual(4.5)
      expect(contrast(t['--teal'], t[bg]), `link on ${bg}`).toBeGreaterThanOrEqual(4.5)
      expect(contrast(t['--star-empty'], t[bg]), `empty star on ${bg}`).toBeGreaterThanOrEqual(3)
      expect(contrast(t['--rule-strong'], t[bg]), `field border on ${bg}`).toBeGreaterThanOrEqual(3)
    }
    for (const bg of ['--paper', '--paper-low']) {
      expect(contrast(t['--star-on'], t[bg]), `star on ${bg}`).toBeGreaterThanOrEqual(4.5)
      expect(contrast(t['--progress'], t[bg]), `progress on ${bg}`).toBeGreaterThanOrEqual(1.8)
    }
    expect(contrast(t['--on-teal'], t['--teal']), 'chosen chip').toBeGreaterThanOrEqual(4.5)
    expect(contrast(t['--on-teal-soft'], t['--teal-soft']), 'chosen item').toBeGreaterThanOrEqual(4.5)
    expect(contrast(t['--on-primary'], t['--primary']), 'main button').toBeGreaterThanOrEqual(4.5)
    expect(contrast(t['--on-bar'], t['--bar']), 'top bar').toBeGreaterThanOrEqual(4.5)
    expect(contrast(t['--word'], t['--bar']), 'name').toBeGreaterThanOrEqual(4.5)
    expect(contrast(t['--bar-error'], t['--bar']), 'not saved').toBeGreaterThanOrEqual(4.5)
    expect(contrast(t['--on-tabs'], t['--tabs']), 'tabs').toBeGreaterThanOrEqual(4.5)
    expect(contrast(t['--tab-on'], t['--tab-on-back'] ?? t['--tabs']), 'open tab').toBeGreaterThanOrEqual(4.5)
  })

  it.each(Object.entries(looks).filter(([k]) => k !== 'ink'))('%s keeps an error apart from the accent', (_name, t) => {
    // Ink has one colour: there an error is underlined instead.
    for (const accent of ['--teal', '--primary', '--progress']) expect(distance(t['--error'], t[accent]), accent).toBeGreaterThanOrEqual(8)
  })

  it.each(Object.entries(looks).filter(([k]) => k !== 'ink'))('%s has shelves of clearly different colours', (_name, t) => {
    const shelves = ['reading', 'to-read', 'read', 'unfinished', 'wishlist'].map((s) => t[`--status-${s}`])
    for (const [i, a] of shelves.entries()) {
      expect(contrast(a, t['--paper-low']), a).toBeGreaterThanOrEqual(1.8)
      for (const b of shelves.slice(i + 1)) expect(distance(a, b), `${a} ${b}`).toBeGreaterThanOrEqual(8)
    }
  })

  it('inkIsOnlyBlackAndOnlyWhite', () => {
    const start = css.indexOf(":root[data-theme='ink'] {")
    const ink = css.slice(start)
    const other = [...ink.matchAll(/#[0-9a-f]{3,8}\b/gi)].map((m) => m[0].toLowerCase()).filter((c) => !['#000', '#fff', '#000000', '#ffffff'].includes(c))
    expect(other).toEqual([])
    expect(ink).not.toMatch(/opacity: 0\.[1-9]|rgb\(/)
    // Real covers keep their colours: nothing in this look filters a picture.
    expect(ink).not.toMatch(/grayscale/)
  })

  it('brainshelfInALookKeepsTheReadersOwnRowReadable', () => {
    // The row is painted in the look's chosen colour, black in Paperback and Ink; its text was the page's black ink.
    const row = css.match(/\.bs-themed \.board-row\.me\s*\{([^}]*)\}/)?.[1] ?? ''
    for (const token of ['--ink', '--ink-soft', '--bs-gold-ink']) expect(row).toContain(`${token}: var(--on-teal-soft)`)
    // Ink's gold is black, so what stands on it is white.
    expect(css).toMatch(/\[data-theme='ink'\] \.brainshelf\.bs-themed \{[^}]*--bs-gold-fill: #000000; --bs-on-gold: #ffffff/)
  })

  it('brainshelfsUnlitStarsAreOutlinesInALook', () => {
    expect(css).toMatch(/\.bs-themed \.bs-star:not\(\.bs-star--on\) \{[^}]*color: transparent; -webkit-text-stroke: /)
  })

  it('thePaperbacksPageBandLeavesBrainshelfAlone', () => {
    // Its tabs stand right above the heading, and the band covered them.
    const bands = [...css.matchAll(/main > h1:not\(([^)]*)\)/g)].map((m) => m[1])
    expect(bands.length).toBeGreaterThan(0)
    for (const except of bands) expect(except).toContain('.brainshelf *')
  })

  it('theYearInReviewOpensAndIsTitledLikeEveryOtherPage', () => {
    // Its heading stands in a row with Share, not straight in the page.
    const bands = css.split('\n').filter((line) => line.includes("[data-theme='paperback']") && line.includes('main > h1:not('))
    expect(bands.length).toBe(2)
    for (const band of bands) expect(band).toContain('.review-page__head')
    // theme.css prints the card's title thin for Classic: a look has its own weight.
    expect(css).toMatch(/:root:not\(\[data-theme\^='classic'\]\) \.review-card__title \{ font-weight: var\(--head\); \}/)
  })

  it('onlyLibraviosButtonsArePills', () => {
    // theme.css rounds these for Classic; the looks have their own corners.
    const corners = css.match(/:is\(([^)]*)\) \{ border-radius: var\(--chip, 99px\); \}/)?.[1] ?? ''
    for (const button of ['.quote-card__share', '.stats__review']) expect(corners).toContain(button)
  })

  it('inkUnderlinesEveryKindOfErrorAndEveryRedButton', () => {
    // Every text the other looks print in the error colour; a like isn't one.
    const theme = read('src/theme.css').replace(/\/\*[\s\S]*?\*\//g, '')
    const red = [...theme.matchAll(/([^{}]+)\{[^}]*[; {]color: var\(--error\)/g)].flatMap((m) => m[1].split(',')).map((s) => s.trim()).filter((s) => !s.includes('feed-like'))
    expect(red.length).toBeGreaterThanOrEqual(6)
    const ink = css.match(/\[data-theme='ink'\] :is\(([^)]*)\) \{[^}]*text-decoration: underline/)?.[1] ?? ''
    for (const selector of red) expect(ink, selector).toContain(selector.replace(/^\.welcome-sheet /, '').replace(/^button(?=\.club)/, ''))
    expect(ink).toContain("small[role='alert']")
  })

  it('thePaperbacksPageColoursCarryWhiteText', () => {
    const pages = [...css.matchAll(/--page: (#[0-9a-f]{6})/g)].map((m) => m[1])
    expect(pages.length).toBeGreaterThanOrEqual(4)
    for (const page of pages) expect(contrast('#ffffff', page), page).toBeGreaterThanOrEqual(4.5)
  })

  it('theOpenTabStaysReadableUnderAFinger', () => {
    // A phone keeps the tab it tapped hovered: a hover colour of its own made Ink's open tab black on black.
    expect(css).not.toMatch(/\.bottom-bar [^{]*:hover[^{]*\{[^}]*color:/)
  })

  it('whatStandsOnAColouredBarKeepsTheBarBehindItWhenHovered', () => {
    // The page's paper behind the bar's own white text left nothing to read.
    const bar = css.match(/\.app-bar :is\(([^)]*)\):hover:not\(:disabled\) \{ background: color-mix\(in srgb, var\(--on-bar\)/)?.[1] ?? ''
    for (const button of ['.me__button', '.bell', '.jump-hint']) expect(bar).toContain(button)
    expect(css).toMatch(/\[data-theme='paperback'\] \.club-top :is\(\.club-back, \.club-icon-button\):hover:not\(:disabled\) \{ background: rgb\(255 255 255 \/ 0\.\d+\)/)
  })

  it('azulejosBookDetailsHaveAPlateOfTheirOwnOnTheTiles', () => {
    expect(css).toMatch(/\[data-theme='azulejo'\] \.cover-slider__panel:not\(:first-child\) \{[^}]*background: #ffffff; border: 2px solid #1b49a8/)
  })

  it('looksThatAreAlwaysLightOrDarkKeepTheirScheme', () => {
    for (const look of ['azulejo', 'catalogue', 'paperback', 'ink']) {
      expect(css, look).toMatch(new RegExp(`:root\\[data-theme='${look}'\\] \\{\\s*color-scheme: light;`))
    }
    expect(css).toMatch(/:root\[data-theme='reading-room'\] \{\s*color-scheme: dark;/)
  })

  it('looksWithAWhiteTopBarGetTheDarkStatusStripInTheInstalledApp', () => {
    const start = css.indexOf('@media (display-mode: standalone) {')
    const block = css.slice(start, css.indexOf('\n}\n', start))
    for (const look of ['paperback', 'ink']) expect(block, look).toContain(`[data-theme='${look}'] body::before`)
    expect(block).toMatch(/height:\s*env\(safe-area-inset-top\)/)
  })

  it('classicIsNeverTouched', () => {
    // Every rule of this file names a look or leaves Classic out.
    const bare = css.replace(/\/\*[\s\S]*?\*\//g, '')
    for (const [, selector] of bare.matchAll(/(?:^|[{}])\s*([^{}@]+)\{/g)) {
      let depth = 0
      const parts = ['']
      for (const c of selector) {
        depth += c === '(' ? 1 : c === ')' ? -1 : 0
        if (c === ',' && depth === 0) parts.push('')
        else parts[parts.length - 1] += c
      }
      for (const part of parts) {
        if (/^\s*(from|to|\d+%)\s*$/.test(part)) continue
        expect(part.trim()).toMatch(/\[data-theme='(libravio|reading-room|azulejo|catalogue|paperback|ink)'\]|:not\(\[data-theme\^='classic'\]\)/)
      }
    }
  })

  it('everyPageLoadsTheLooksAfterTheTheme', () => {
    const main = read('src/main.tsx')
    expect(main.indexOf("'./looks.css'")).toBeGreaterThan(main.indexOf("'./theme.css'"))
  })
})
