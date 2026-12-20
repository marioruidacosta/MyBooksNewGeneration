import { describe, expect, it } from 'vitest'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'

const css = readFileSync(resolve(process.cwd(), 'src/brainshelf/brainshelf.css'), 'utf8')
const rule = (selector: string) => css.match(new RegExp(`${selector.replace(/\./g, '\\.')}\\s*\\{([^}]*)\\}`, 'g'))?.join(' ') ?? ''

describe('brainshelf.css', () => {
  it('theFirstLineQuoteUsesInkNotLibraviosClothColours', () => {
    // Libravio's own .quote-card is cloth with light text; on the pale First Line card that text vanished.
    const quote = rule('.brainshelf .quote-card')
    expect(quote).toMatch(/color:\s*var\(--ink\)/)
    expect(quote).toMatch(/background-image:\s*none/)
    expect(quote).toMatch(/box-shadow:\s*none/)
  })
})
