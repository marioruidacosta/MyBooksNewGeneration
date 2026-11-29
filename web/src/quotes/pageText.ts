/** A word read from a photo of a page, in reading order: its box on the photo, and its line and paragraph (running indexes). */
export type PageWord = {
  text: string
  box: { x0: number; y0: number; x1: number; y1: number }
  line: number
  paragraph: number
}

/**
 * Text read from a photo of a page, tidied for a quote (as the app's tidyPageText): lines broken only by the page's
 * width are joined, a word hyphenated across lines is put back together, and paragraphs (blank lines) are kept.
 */
export function tidyPageText(text: string): string {
  return text
    .replace(/\r\n/g, '\n')
    .split(/\n\s*\n/)
    .map((paragraph) =>
      paragraph
        .split('\n')
        .map((l) => l.trim())
        .filter((l) => l !== '')
        .reduce((joined, line) => {
          if (joined === '') return line
          // "conven-\ntion" was one word; "well-\nknown" loses its hyphen too, which is rarer.
          const hyphenated =
            joined.endsWith('-') && joined.length > 1 && /\p{L}/u.test(joined[joined.length - 2]) && /^\p{Ll}/u.test(line)
          return hyphenated ? joined.slice(0, -1) + line : `${joined} ${line}`
        }, ''),
    )
    .filter((p) => p !== '')
    .join('\n\n')
}

/** The text of the words from [from] to [to] (either order, both included), with the page's lines and paragraphs, tidied. */
export function passage(words: PageWord[], from: number, to: number): string {
  const first = Math.max(0, Math.min(from, to))
  const last = Math.min(words.length - 1, Math.max(from, to))
  let raw = ''
  for (let i = first; i <= last; i++) {
    const w = words[i]
    const before = words[i - 1]
    if (i > first) raw += w.paragraph !== before.paragraph ? '\n\n' : w.line !== before.line ? '\n' : ' '
    raw += w.text
  }
  return tidyPageText(raw)
}

/** The word under a tap at ([x], [y]), or the nearest one to it; -1 when there are no words. */
export function nearestWord(words: PageWord[], x: number, y: number): number {
  let best = -1
  let bestDistance = Infinity
  words.forEach((w, i) => {
    const dx = Math.max(w.box.x0 - x, 0, x - w.box.x1)
    const dy = Math.max(w.box.y0 - y, 0, y - w.box.y1)
    const distance = Math.hypot(dx, dy)
    if (distance < bestDistance) {
      best = i
      bestDistance = distance
    }
  })
  return best
}
