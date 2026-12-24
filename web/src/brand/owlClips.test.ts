import { existsSync } from 'node:fs'
import { resolve } from 'node:path'
import { describe, expect, it } from 'vitest'
import { OCCASIONS } from './occasion'
import { clipSrc, frameAt } from './owlClips'

/** Which of a clip's frames shows when; 0 is the still owl. The app's OwlMoveTest.kt has the same numbers. */
describe('the movements', () => {
  it('theTurnBeginsAndEndsOnTheStillOwl', () => {
    expect([-1, 0, 39, 40, 1199, 1200].map((ms) => frameAt('turn', ms))).toEqual([0, 1, 1, 2, 0, null])
  })

  it('theReadingOwlRestsBetweenPlaysAndStopsAfterThree', () => {
    expect([0, 1160, 7159, 7160, 14320, 15479, 15480].map((ms) => frameAt('page', ms))).toEqual([1, 0, 0, 1, 1, 0, null])
  })

  it('theHopPlaysOnce', () => {
    expect([0, 1040, 1119, 1120].map((ms) => frameAt('hop', ms))).toEqual([1, 27, 0, null])
  })

  it('everyClipExists', () => {
    expect(clipSrc('turn', 'winter')).toBe('/MyBooksNewGeneration/app/owl/turn-winter.webp')
    const all = [clipSrc('page'), clipSrc('hop'), ...OCCASIONS.flatMap((o) => [clipSrc('turn', o), clipSrc('page', o)])]
    expect(all).toHaveLength(38)
    const file = (address: string) => resolve(process.cwd(), 'public', address.replace(import.meta.env.BASE_URL, ''))
    expect(all.filter((a) => !existsSync(file(a)))).toEqual([])
  })
})
