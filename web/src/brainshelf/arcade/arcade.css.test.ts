import { describe, expect, it } from 'vitest'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'

const css = readFileSync(resolve(process.cwd(), 'src/brainshelf/arcade/arcade.css'), 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
// A look's palette: its root block, and its block for the elements that set a game colour (--c).
const block = (look: string) =>
  [...css.matchAll(new RegExp(`\\.brainshelf\\.${look}(?: \\[style\\*='--c'\\])?\\s*\\{([^}]*)\\}`, 'g'))].map((m) => m[1]).join('')
const slots = (look: string) => [...block(look).matchAll(/(--bs-[a-z-]+|--gold-deep)\s*:/g)].map((m) => m[1]).sort()

describe('arcade.css', () => {
  it('onlyThePaletteBlocksHoldLiteralColours', () => {
    // Every other rule reads tokens, so the arcade and the Follow look share one set of rules.
    const outside = css.replace(/\.brainshelf\.(bs-look|bs-arcade|bs-themed)(?: \[style\*='--c'\])?\s*\{[^}]*\}/g, '')
    expect(outside.match(/#[0-9a-fA-F]{3,8}\b|rgb\((?!0 0 0 )[^)]*\)/g) ?? []).toEqual([])
  })

  it('theTileTitleTakesTheTileInkNotTheThemesHeadingColour', () => {
    // theme.css paints every h2 in --ink: light on Night's tiles, which are light in the Follow look.
    const title = css.match(/\.brainshelf \.bs-tile__title\s*\{([^}]*)\}/)?.[1] ?? ''
    expect(title).toMatch(/color:\s*var\(--bs-tile-ink\)/)
  })

  it('theLookReachesTheBottomOfTheWindowOnAShortPage', () => {
    // min-height: 100% did nothing (the root has no height), so a short board ended in the app's paper.
    expect(css).toMatch(/#root:has\(> \.brainshelf\.bs-look\)\s*\{[^}]*min-height:\s*100dvh[^}]*display:\s*flex[^}]*flex-direction:\s*column/)
    expect(css).toMatch(/#root > \.brainshelf\.bs-look\s*\{[^}]*flex:\s*1 0 auto/)
  })

  it('theFollowLookFillsEverySlotArcadeFills', () => {
    expect(slots('bs-arcade').length).toBeGreaterThanOrEqual(10)
    expect(slots('bs-themed')).toEqual(slots('bs-arcade'))
  })
})
