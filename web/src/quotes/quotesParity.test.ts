import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { describe, expect, it } from 'vitest'
import { QUOTES, type BookQuote } from './quotes'

const KOTLIN = join(__dirname, '../../../shared/src/commonMain/kotlin/com/mcosta/mybooks/quotes/BookQuotes.kt')

/** A Kotlin string literal's text: \n, \", \\ and \$ as the characters they stand for. */
const unescape = (s: string) => s.replace(/\\(.)/g, (_, c: string) => (c === 'n' ? '\n' : c))

// A raw $ isn't text in Kotlin (it starts a template), so only \$ is read as one.
const FIELD = String.raw`"((?:[^"\\$]|\\.)*)"`
const LINE = new RegExp(
  String.raw`^\s*BookQuote\(text = ${FIELD}, author = ${FIELD}, work = ${FIELD}, lang = ${FIELD}, wiki = ${FIELD}\),$`,
)

/** Every BookQuote(...) line of the Kotlin list, in order. */
function parse(kotlin: string): BookQuote[] {
  return kotlin.split('\n').flatMap((line) => {
    const m = LINE.exec(line)
    if (!m) return []
    const [text, author, work, lang, wiki] = m.slice(1).map(unescape)
    return [{ text, author, work, lang, wiki }]
  })
}

describe('the quotes in both apps', () => {
  it('androidHasTheSameList', () => {
    const kotlin = readFileSync(KOTLIN, 'utf8')
    expect(parse(kotlin)).toEqual(QUOTES.map((q) => ({ ...q })))
    // Every entry line was read: none written in a shape the parser skips.
    expect(kotlin.split('\n').filter((l) => l.trim().startsWith('BookQuote(text'))).toHaveLength(QUOTES.length)
  })

  it('parserKeepsEscapes', () => {
    const line = String.raw`    BookQuote(text = "Say \"hi\"\nfor \$5 \\ more", author = "A", work = "W", lang = "en", wiki = "en:A"),`
    expect(parse(line)).toEqual([{ text: 'Say "hi"\nfor $5 \\ more', author: 'A', work: 'W', lang: 'en', wiki: 'en:A' }])
  })

  it('parserRefusesAnUnescapedDollar', () => {
    // Kotlin would read $name as a template, not as the text: such a line must not pass as parsed.
    const line = String.raw`    BookQuote(text = "Pay $price now", author = "A", work = "W", lang = "en", wiki = "en:A"),`
    expect(parse(line)).toEqual([])
  })

  it('aboutAHundred', () => {
    expect(QUOTES.length).toBeGreaterThanOrEqual(95)
    expect(QUOTES.length).toBeLessThanOrEqual(105)
  })

  it('noDuplicates', () => {
    expect(new Set(QUOTES.map((q) => q.text)).size).toBe(QUOTES.length)
  })

  it('atMostThreeByAnyAuthor', () => {
    const by = new Map<string, number>()
    for (const q of QUOTES) by.set(q.wiki, (by.get(q.wiki) ?? 0) + 1)
    expect([...by].filter(([, n]) => n > 3)).toEqual([])
  })
})
