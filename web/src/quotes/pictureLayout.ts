/**
 * Where everything goes on a quote's picture: the shape grows from 4:5 to 9:16 before the quote's type gets smaller, and
 * the quote is never cut. Pure, so the arithmetic is tested; the Android app's QuotePictureLayout.kt is the same, number
 * for number.
 */

export type PictureFont = 'quote' | 'title' | 'author'
/** How wide [text] is in pixels, in [font] at [size] px. */
export type Measure = (text: string, font: PictureFont, size: number) => number

export type PictureLayout = {
  width: 1080
  height: number
  quoteSize: number
  quoteLines: string[]
  titleLines: string[]
  authorLines: string[]
  /** Where the first quote line's top is: the content sits centred when the picture is taller than it needs. */
  top: number
}

export const PICTURE = {
  width: 1080,
  minHeight: 1350,
  storyHeight: 1920,
  band: 28,
  marginX: 96,
  marginTop: 120,
  marginBottom: 96,
  quoteSize: 54,
  quoteStep: 4,
  quoteFloor: 30,
  quoteLineHeight: 1.4,
  gap: 64,
  coverWidth: 120,
  coverHeight: 180,
  coverGap: 40,
  titleSize: 38,
  authorSize: 32,
  creditLineHeight: 1.3,
  creditGap: 8,
  creditMaxLines: 2,
  markSize: 26,
  markInset: 40,
  /** 1080 less the side margins. */
  quoteWidth: 1080 - 2 * 96,
  /** The quote's width less the cover and its gap. */
  creditWidth: 1080 - 2 * 96 - 120 - 40,
} as const

const ELLIPSIS = '…'

/** A word wider than the line, in pieces that each fit (at least one letter each). */
function splitWord(word: string, fits: (s: string) => boolean): string[] {
  const out: string[] = []
  let piece = ''
  for (const c of word) {
    if (piece !== '' && !fits(piece + c)) {
      out.push(piece)
      piece = ''
    }
    piece += c
  }
  if (piece !== '') out.push(piece)
  return out
}

/** [text] in lines no wider than [width]: by words, the text's own line breaks kept, a word too wide split. */
function wrap(text: string, width: number, measure: (s: string) => number): string[] {
  const fits = (s: string) => measure(s) <= width
  const lines: string[] = []
  for (const paragraph of text.split('\n')) {
    let line = ''
    for (const word of paragraph.split(/\s+/).filter((w) => w !== '')) {
      const next = line === '' ? word : `${line} ${word}`
      if (fits(next)) {
        line = next
        continue
      }
      if (line !== '') lines.push(line)
      if (fits(word)) {
        line = word
        continue
      }
      const pieces = splitWord(word, fits)
      lines.push(...pieces.slice(0, -1))
      line = pieces[pieces.length - 1]
    }
    lines.push(line)
  }
  return lines
}

/** At most [max] lines; past that, the last one kept ends in "…" (and still fits). */
function clip(lines: string[], max: number, width: number, measure: (s: string) => number): string[] {
  if (lines.length <= max) return lines
  const kept = lines.slice(0, max)
  let last = kept[max - 1]
  while (last !== '' && measure(last + ELLIPSIS) > width) {
    const space = last.lastIndexOf(' ')
    last = space > 0 ? last.slice(0, space) : [...last].slice(0, -1).join('')
  }
  kept[max - 1] = last + ELLIPSIS
  return kept
}

export function layoutPicture(text: string, title: string, authors: string, page: number | null, measure: Measure): PictureLayout {
  const P = PICTURE
  const credit = (s: string, font: PictureFont, size: number) =>
    clip(wrap(s, P.creditWidth, (x) => measure(x, font, size)), P.creditMaxLines, P.creditWidth, (x) => measure(x, font, size))
  const titleLines = credit(title, 'title', P.titleSize)
  const authorLine = page === null ? authors : `${authors} · p. ${String(page)}`
  const authorLines = authorLine.trim() === '' ? [] : credit(authorLine, 'author', P.authorSize)
  const creditHeight = Math.max(
    P.coverHeight,
    titleLines.length * P.titleSize * P.creditLineHeight + P.creditGap + authorLines.length * P.authorSize * P.creditLineHeight,
  )

  const at = (size: number) => {
    const quoteLines = wrap(text.trim(), P.quoteWidth, (x) => measure(x, 'quote', size))
    const content = Math.ceil(quoteLines.length * size * P.quoteLineHeight + P.gap + creditHeight)
    return { size, quoteLines, content, needed: P.band + P.marginTop + content + P.marginBottom }
  }

  let size: number = P.quoteSize
  let chosen = at(size)
  while (chosen.needed > P.storyHeight && size - P.quoteStep >= P.quoteFloor) {
    size -= P.quoteStep
    chosen = at(size)
  }
  const height = Math.max(chosen.needed, P.minHeight)
  return {
    width: P.width,
    height,
    quoteSize: chosen.size,
    quoteLines: chosen.quoteLines,
    titleLines,
    authorLines,
    top: P.band + P.marginTop + Math.floor((height - chosen.needed) / 2),
  }
}
