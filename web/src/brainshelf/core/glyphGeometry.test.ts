import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { describe, expect, it } from 'vitest'
import { EDGES, dot, segments } from './glyphGeometry'

describe('glyphGeometry', () => {
  it('edges match the backend file', () => {
    const text = readFileSync(resolve(__dirname, '../../../../supabase/functions/_shared/brainshelf/engine/glyph/glyphs.ts'), 'utf8')
    const start = text.indexOf('export const EDGES')
    expect(start).toBeGreaterThanOrEqual(0)
    const body = text.substring(start, text.indexOf('];', start))
    const afterEquals = body.substring(body.indexOf('=') + 1)
    const pairs = [...afterEquals.matchAll(/\[\s*(\d+)\s*,\s*(\d+)\s*]/g)].map((m) => [Number(m[1]), Number(m[2])])
    expect(pairs).toHaveLength(20)
    expect(EDGES).toEqual(pairs)
  })

  it('segments of a glyph', () => {
    expect(segments((1 << 0) | (1 << 12))).toEqual([[0, 1], [0, 4]])
  })

  it('dots are row major on a 3x3 grid', () => {
    expect(dot(0)).toEqual([0, 0])
    expect(dot(2)).toEqual([2, 0])
    expect(dot(4)).toEqual([1, 1])
    expect(dot(8)).toEqual([2, 2])
  })
})
