/** A line of text read off a cover photo, top to bottom, with the height of its letters in pixels. */
export type CoverLine = { text: string; height: number }

/** A line this much shorter than the tallest isn't part of the title. */
const TITLE_HEIGHT_SHARE = 0.75

/** Little words of names and titles, left in small letters ("Eça de Queirós", "O Crime do Padre Amaro"). */
const SMALL_WORDS = new Set([
  'a', 'o', 'as', 'os', 'e', 'de', 'da', 'do', 'das', 'dos', 'em', 'na', 'no', 'nas', 'nos', 'um', 'uma',
  'the', 'of', 'and', 'in', 'on', 'to', 'for', 'an', 'van', 'von', 'der', 'den', 'di', 'du', 'del', 'la', 'le', 'y',
])

const letters = (text: string) => (text.match(/\p{L}/gu) ?? []).length
const isUpper = (c: string) => c !== c.toLowerCase() && c === c.toUpperCase()
const wordsOf = (text: string) => text.split(/\s+/).filter((w) => w.length > 0)

/** Mostly letters: a line of words, not a price, a code or a smudge. */
const isWords = (text: string) => letters(text) >= 2 && letters(text) * 2 >= text.replace(/\s/g, '').length

/** A cover in capitals ("O PRIMO BASÍLIO") written as a title ("O Primo Basílio"); a line with small letters stays. */
function asWritten(text: string): string {
  if (/\p{Ll}/u.test(text)) return text
  return wordsOf(text)
    .map((word, i) => {
      const lower = word.toLowerCase()
      return i > 0 && SMALL_WORDS.has(lower) ? lower : lower.charAt(0).toUpperCase() + lower.slice(1)
    })
    .join(' ')
}

/** 2 to 4 capitalised words, with only little words between them, and no digits: a person's name. */
function isNameLike(text: string): boolean {
  if (/\d/.test(text)) return false
  const words = wordsOf(text)
  const names = words.filter((w) => isUpper(w.charAt(0)))
  return names.length >= 2 && names.length <= 4 && words.every((w) => isUpper(w.charAt(0)) || SMALL_WORDS.has(w.toLowerCase()))
}

/**
 * A first guess at the title and author from the lines read off a front cover, as the app's `guessTitleAuthor`; both
 * are shown for the reader to correct. The title is the tallest line of words, with the lines just above and below it
 * in nearly the same size; the author is the tallest other line that looks like a name. Blank when nothing fits.
 */
export function guessTitleAuthor(lines: CoverLine[]): { title: string; authors: string } {
  const words = lines.map((l) => ({ ...l, text: l.text.trim() })).filter((l) => isWords(l.text))
  if (words.length === 0) return { title: '', authors: '' }
  let tallest = 0
  words.forEach((l, i) => {
    if (l.height > words[tallest].height) tallest = i
  })
  const tall = (i: number) => words[i].height >= words[tallest].height * TITLE_HEIGHT_SHARE
  let first = tallest
  while (first > 0 && tall(first - 1)) first--
  let last = tallest
  while (last < words.length - 1 && tall(last + 1)) last++
  const title = asWritten(words.slice(first, last + 1).map((l) => l.text).join(' '))
  const author = words
    .filter((_, i) => i < first || i > last)
    .map((l) => ({ ...l, text: asWritten(l.text) }))
    .filter((l) => isNameLike(l.text))
    .reduce<CoverLine | null>((best, l) => (best === null || l.height > best.height ? l : best), null)
  return { title, authors: author?.text ?? '' }
}
