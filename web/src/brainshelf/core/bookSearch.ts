export type BookChoice = { id: string; title: string; author: string }

/** Lower case, accents stripped. */
export function normalize(text: string): string {
  return text.normalize('NFD').replace(/\p{M}+/gu, '').toLowerCase()
}

/** Apostrophes are dropped first, so "Alice's" and "alices" are the same word. */
function words(text: string): string[] {
  return normalize(text)
    .replace(/['\u2019]/g, '')
    .split(/[^\p{L}\p{N}]+/u)
    .filter((w) => w.length > 0)
}

/** Type-ahead over the First Line choices: every query word must start a word of the title or author. */
export function filterBooks(choices: BookChoice[], query: string, limit = 20): BookChoice[] {
  const wanted = words(query)
  if (wanted.length === 0) return []
  return choices
    .filter((c) => {
      const have = [...words(c.title), ...words(c.author)]
      return wanted.every((w) => have.some((h) => h.startsWith(w)))
    })
    .slice(0, limit)
}
