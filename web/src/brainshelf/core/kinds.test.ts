import { describe, expect, it } from 'vitest'
import { KINDS } from './kinds'

describe('kinds', () => {
  it('lists the six kinds in display order, Books Quiz last', () => {
    expect(KINDS).toEqual(['secret_rule', 'glyph', 'bridge', 'first_line', 'shelf_order', 'books_quiz'])
  })
})
