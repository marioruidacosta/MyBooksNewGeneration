import type { Book } from '../sync/model'
import { catalogTitleKey, searchKey } from '../text/keys'

// What was said, in English or Portuguese, as the app's `VoiceCommands.kt`: both are tested with voice/phrases.json.

export type Heard =
  | { kind: 'search'; words: string }
  /** The page reached; of the book being read when no title was said. */
  | { kind: 'page'; page: number; title: string | null }
  | { kind: 'finished'; title: string | null }
  | { kind: 'add'; title: string; status: 'TO_READ' | 'WISHLIST' }
  | { kind: 'where'; title: string }

export type Command = Exclude<Heard, { kind: 'search' }>

/** A page spoken as a word: the small numbers are often written out. */
const NUMBERS = [
  ['one', 'um', 'uma'], ['two', 'dois', 'duas'], ['three', 'tres'], ['four', 'quatro'], ['five', 'cinco'],
  ['six', 'seis'], ['seven', 'sete'], ['eight', 'oito'], ['nine', 'nove'], ['ten', 'dez'],
]
const NUMBER = String.raw`\d{1,3}(?:[.,]\d{3})+|\d+|${NUMBERS.flat().join('|')}`
const numberOf = (text: string): number => {
  const word = NUMBERS.findIndex((names) => names.includes(text))
  return word >= 0 ? word + 1 : Number(text.replace(/[.,]/g, ''))
}

// Each pattern reads the words without accents or capitals; `title` is then taken from the words as they were said.
const PAGE = [
  new RegExp(String.raw`^(?:(?:i'm|im|i am) )?(?:now )?(?:(?:on|at) )?page (?<page>${NUMBER})(?: (?:of|in|on) (?<title>.+))?$`),
  new RegExp(String.raw`^(?:(?:estou|vou|ja vou|ja estou|cheguei) )?(?:(?:na|a) )?pagina (?<page>${NUMBER})(?: (?:de|do|da|dos|das|no|na|em) (?<title>.+))?$`),
]
const FINISHED = [
  /^(?:(?:i|i've|ive|i have) )?(?:just )?finished(?: reading)?(?: (?<title>.+))?$/,
  /^(?:ja )?(?:acabei|terminei)(?: de ler)?(?: (?<title>.+))?$/,
]
const ADD: [RegExp, 'TO_READ' | 'WISHLIST'][] = [
  [/^(?:add|put) (?<title>.+?) (?:(?:to|on|in) )?(?:my )?(?:to buy|wish ?list)(?: list)?$/, 'WISHLIST'],
  [/^(?:add|put) (?<title>.+?) (?:(?:to|on|in) )?(?:my )?(?:to read|to-read|reading list)(?: list)?$/, 'TO_READ'],
  [/^i want to buy (?<title>.+)$/, 'WISHLIST'],
  [/^i want to read (?<title>.+)$/, 'TO_READ'],
  [/^add (?<title>.+)$/, 'TO_READ'],
  [/^(?:adiciona|adicionar|acrescenta|junta|poe|mete) (?<title>.+?) (?:(?:a|na) lista )?(?:(?:para|por|a|de) )?(?:comprar|compras|desejos)$/, 'WISHLIST'],
  [/^(?:adiciona|adicionar|acrescenta|junta|poe|mete) (?<title>.+?) (?:(?:a|na) lista )?(?:(?:para|por|a|de) )?(?:ler|leitura)$/, 'TO_READ'],
  [/^quero comprar (?<title>.+)$/, 'WISHLIST'],
  [/^quero ler (?<title>.+)$/, 'TO_READ'],
  [/^(?:adiciona|adicionar|acrescenta) (?<title>.+)$/, 'TO_READ'],
]
const WHERE = [
  /^where(?:'s| is| are| did i put) (?:my (?:copy of )?)?(?<title>.+)$/,
  /^onde (?:e que )?(?:eu )?(?:esta|estao|pus|guardei|deixei|tenho) (?<title>.+)$/,
]

/** Words that name the book in hand and no title. */
const THIS_BOOK = new Set(['it', 'this', 'my book', 'the book', 'this book', 'o livro', 'o meu livro', 'este livro', 'este', 'livro'])

/** What [said] asks for; a search for its words when it is no command. */
export function hear(said: string): Heard {
  const words = said.trim().replace(/[’‘]/g, "'").replace(/[.?!…]+$/, '').split(/\s+/).filter((w) => w !== '')
  const plain = words.map(searchKey).join(' ')
  const match = (pattern: RegExp) => pattern.exec(plain)?.groups
  /** The title as it was said: the last words, as many as the pattern took. */
  const titleOf = (title: string | undefined): string | null => {
    if (title === undefined || THIS_BOOK.has(title)) return null
    const from = plain.lastIndexOf(title)
    const first = plain.slice(0, from).split(' ').length - 1
    const taken = words.slice(first, first + title.split(' ').length)
    const named = /^(?:the book|o livro)$/.test(taken.slice(0, 2).map(searchKey).join(' ')) ? taken.slice(2) : taken
    return named.join(' ')
  }

  for (const pattern of PAGE) {
    const found = match(pattern)
    if (found) return { kind: 'page', page: numberOf(found.page), title: titleOf(found.title) }
  }
  for (const pattern of FINISHED) {
    const found = match(pattern)
    if (found) return { kind: 'finished', title: titleOf(found.title) }
  }
  for (const [pattern, status] of ADD) {
    const title = titleOf(match(pattern)?.title)
    if (title !== null) return { kind: 'add', title, status }
  }
  for (const pattern of WHERE) {
    const title = titleOf(match(pattern)?.title)
    if (title !== null) return { kind: 'where', title }
  }
  return { kind: 'search', words: words.join(' ') }
}

const ARTICLES = new Set(['the', 'a', 'an', 'o', 'os', 'as', 'um', 'uma'])
/** Said between a title and its author: "Emma by Jane Austen". */
const BY = new Set(['by', 'de', 'do', 'da'])

const wordsOf = (text: string): string[] => searchKey(text).split(/[^\p{L}\p{N}]+/u).filter((w) => w !== '')
const withoutArticle = (words: string[]): string[] => (words.length > 1 && ARTICLES.has(words[0]) ? words.slice(1) : words)

const bare = (text: string): string => withoutArticle(wordsOf(text)).join(' ')

/** Whether [said] is all of [title], give or take an article, capitals, accents and a subtitle. */
export const hasTitle = (said: string, title: string): boolean => bare(title) === bare(said) || bare(catalogTitleKey(title)) === bare(said)

/** What [said] asks the app to do; null for a search. The title of a book in the library is a search, whatever it reads like. */
export function commandIn(said: string, books: Book[]): Command | null {
  const heard = hear(said)
  return heard.kind === 'search' || books.some((b) => bare(b.title) === bare(said)) ? null : heard
}

/** The books [title] can mean: those with exactly that title, else those holding its words, else with the author's help. */
export function booksSaid(title: string, books: Book[]): Book[] {
  const said = withoutArticle(wordsOf(title))
  if (said.length === 0 || said.every((w) => ARTICLES.has(w))) return []
  const exact = books.filter((b) => hasTitle(title, b.title))
  if (exact.length > 0) return exact
  const holding = (text: (b: Book) => string, words: string[]) =>
    books.filter((b) => {
      const has = new Set(wordsOf(text(b)))
      return words.every((w) => has.has(w))
    })
  const inTitle = holding((b) => b.title, said)
  return inTitle.length > 0 ? inTitle : holding((b) => `${b.title} ${b.authors}`, said.filter((w) => !BY.has(w)))
}
