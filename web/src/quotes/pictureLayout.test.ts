import { describe, expect, it } from 'vitest'
import { layoutPicture, PICTURE, type Measure } from './pictureLayout'

// Every letter half as wide as the type is tall.
const measure: Measure = (text, _font, size) => text.length * size * 0.5
const lay = (text: string, title = 'Sonetos', authors = 'Luís de Camões', page: number | null = null, m = measure) =>
  layoutPicture(text, title, authors, page, m)

describe('layoutPicture', () => {
  it('shortQuoteIsFourByFive', () => {
    const l = lay('Amor é fogo que arde sem se ver.')
    expect(l.width).toBe(1080)
    expect(l.height).toBe(1350)
    expect(l.quoteSize).toBe(54)
  })

  it('longerQuoteGrowsBeforeShrinking', () => {
    const l = lay('abcd '.repeat(100).trim())
    expect(l.quoteSize).toBe(54)
    expect(l.height).toBeGreaterThan(1350)
    expect(l.height).toBeLessThanOrEqual(1920)
  })

  it('veryLongQuoteShrinks', () => {
    const l = lay('abcd '.repeat(400).trim())
    expect(l.quoteSize).toBeLessThan(54)
    expect(l.height).toBeLessThanOrEqual(1920)
  })

  it('atTheFloorItGrowsPastStory', () => {
    const wide: Measure = (text, font, size) => measure(text, font, size) * 4
    const l = lay('abcd '.repeat(400).trim(), 'Sonetos', 'Luís de Camões', null, wide)
    expect(l.quoteSize).toBe(30)
    expect(l.height).toBeGreaterThan(1920)
  })

  it('noWordIsLost', () => {
    const text = 'Sobre a nudez forte da verdade, o manto diáfano da fantasia. '.repeat(20).trim()
    expect(lay(text).quoteLines.join(' ').split(/\s+/)).toEqual(text.split(/\s+/))
  })

  it('keepsParagraphBreaks', () => {
    expect(lay('One.\nTwo.').quoteLines).toEqual(['One.', 'Two.'])
  })

  it('breaksAWordWiderThanTheLine', () => {
    const l = lay('x'.repeat(200))
    expect(l.quoteLines.length).toBeGreaterThan(1)
    expect(l.quoteLines.join('')).toBe('x'.repeat(200))
    for (const line of l.quoteLines) expect(measure(line, 'quote', l.quoteSize)).toBeLessThanOrEqual(PICTURE.quoteWidth)
  })

  it('nonBreakingSpacesSplitWordsAsOnAndroid', () => {
    expect(lay(`${'a'.repeat(30)}\u00a0${'b'.repeat(30)}`).quoteLines).toEqual(['a'.repeat(30), 'b'.repeat(30)])
  })

  it('longTitleIsTwoLinesWithEllipsis', () => {
    const l = lay('Short.', Array.from({ length: 60 }, (_, i) => `word${String(i)}`).join(' '))
    expect(l.titleLines).toHaveLength(2)
    expect(l.titleLines[1].endsWith('…')).toBe(true)
    expect(measure(l.titleLines[1], 'title', PICTURE.titleSize)).toBeLessThanOrEqual(PICTURE.creditWidth)
  })

  it('pageGoesInTheAuthorLine', () => {
    const l = lay('It is a far, far better thing.', 'A Tale of Two Cities', 'Charles Dickens', 390)
    expect(l.authorLines[0]).toBe('Charles Dickens · p. 390')
  })
})
