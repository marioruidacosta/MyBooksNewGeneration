import { describe, expect, it } from 'vitest'
import { KINDS } from './kinds'

describe('kinds', () => {
  it('lists the five kinds in display order', () => {
    expect(KINDS).toEqual(['secret_rule', 'glyph', 'bridge', 'first_line', 'shelf_order'])
  })
})
