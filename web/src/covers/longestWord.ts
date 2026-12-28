/** Letters clearly narrower or wider than the rest, as parts of an ordinary letter's width; every serif and sans the looks use is near these. */
const width = (c: string) => (/[iljtfrIJ.,;:'’!|()]/.test(c) ? 0.6 : /[mwMWÆŒ—]/.test(c) ? 1.5 : /\p{Lu}|\d/u.test(c) ? 1.2 : 1)

/** How long the longest word of a title is, in ordinary letters. A line can end after a hyphen, so that ends a word too. */
export function longestWord(title: string): number {
  const words = title.normalize('NFC').split(/\s+|(?<=[-–—/])/)
  return Math.max(1, ...words.map((w) => Math.round([...w].reduce((sum, c) => sum + width(c), 0) * 10) / 10))
}
