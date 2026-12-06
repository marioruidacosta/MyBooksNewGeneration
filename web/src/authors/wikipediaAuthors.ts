import { searchKey } from '../text/keys'

/** An author as Wikipedia describes them. */
export type AuthorInfo = {
  name: string
  /** "escritor português, Nobel da Literatura de 1998 (1922-2010)". */
  description: string | null
  extract: string
  photoUrl: string | null
  /** The Wikipedia page, credited under the text. */
  pageUrl: string | null
}

/** Finds an author's short biography; null when none is found (or there's no network). */
export type AuthorSource = { author(name: string): Promise<AuthorInfo | null> }

type Fetcher = (url: string) => Promise<Response>

const LANGUAGES = ['pt', 'en']

/** Word stems (accent-free, lower case) of the people whose books end up on a shelf (as on Android). */
const WRITER_WORDS = [
  'escritor', 'autor', 'poet', 'romancista', 'novelista', 'ensaista', 'dramaturg', 'jornalista', 'contista',
  'cronista', 'filosof', 'historiador', 'tradutor', 'ilustrador', 'biografo', 'argumentista', 'cartoonista',
  'writer', 'author', 'novelist', 'essayist', 'playwright', 'journalist', 'philosopher', 'historian',
  'translator', 'illustrator', 'biographer', 'screenwriter', 'cartoonist',
]

type Summary = {
  type?: unknown
  title?: unknown
  description?: unknown
  extract?: unknown
  thumbnail?: { source?: unknown }
  content_urls?: { mobile?: { page?: unknown } }
}

const text = (v: unknown): string | null => (typeof v === 'string' && v.trim() !== '' ? v : null)
const https = (v: unknown): string | null => (typeof v === 'string' && v.startsWith('https://') ? v : null)

/**
 * Wikipedia page summaries, a port of Android's WikipediaAuthors: Portuguese Wikipedia first, then English. A page
 * counts only when it describes a writer (or translator, poet, …), so a footballer with the same name isn't shown.
 * Answers, found or not, are kept for the session.
 */
export function createWikipediaAuthors(fetchImpl: Fetcher = (url) => fetch(url, { referrerPolicy: 'no-referrer' })): AuthorSource {
  const known = new Map<string, Promise<AuthorInfo | null>>()

  async function summary(lang: string, name: string): Promise<AuthorInfo | null> {
    try {
      const res = await fetchImpl(`https://${lang}.wikipedia.org/api/rest_v1/page/summary/${encodeURIComponent(name.replace(/ /g, '_'))}`)
      if (!res.ok) return null
      const s = (await res.json()) as Summary | null
      const extract = text(s?.extract)
      if (s?.type !== 'standard' || extract === null) return null
      const description = text(s.description)
      const firstSentence = extract.split('. ')[0]
      const about = searchKey(`${description ?? ''} ${firstSentence}`)
      if (!WRITER_WORDS.some((w) => about.includes(w))) return null
      return {
        name: text(s.title) ?? name,
        description,
        extract,
        photoUrl: https(s.thumbnail?.source),
        pageUrl: https(s.content_urls?.mobile?.page),
      }
    } catch {
      return null
    }
  }

  return {
    author(name: string) {
      const trimmed = name.trim()
      const key = searchKey(trimmed)
      if (key === '') return Promise.resolve(null)
      let found = known.get(key)
      if (!found) {
        found = (async () => {
          for (const lang of LANGUAGES) {
            const info = await summary(lang, trimmed)
            if (info) return info
          }
          return null
        })()
        known.set(key, found)
      }
      return found
    },
  }
}

/** The app's one source, so answers are shared between pages. */
export const wikipediaAuthors: AuthorSource = createWikipediaAuthors()
