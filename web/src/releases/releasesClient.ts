/** Where the nightly job publishes New in Portugal's lists (GitHub Pages); readable from any site. */
export const RELEASES_BASE = 'https://marioruidacosta.github.io/MyBooks/releases/'

/** The genres, in the app's order and words (`ReleaseGenre`). */
export const GENRES = [
  { key: 'crime', label: 'Crime & mystery' },
  { key: 'fantasy', label: 'Fantasy' },
  { key: 'scifi', label: 'Science fiction' },
  { key: 'historical', label: 'Historical novel' },
  { key: 'adventure', label: 'Adventure & travel novels' },
  { key: 'novel', label: 'Novel' },
  { key: 'stories', label: 'Short stories & tales' },
  { key: 'poetry', label: 'Poetry' },
  { key: 'theatre', label: 'Theatre' },
  { key: 'essays', label: 'Essays' },
  { key: 'biography', label: 'Biography, memoirs & chronicles' },
  { key: 'humour', label: 'Humour & satire' },
  { key: 'literature', label: 'Other literature' },
  { key: 'language', label: 'Language & linguistics' },
  { key: 'children', label: "Children's & young adult" },
  { key: 'general', label: 'General, information & computing' },
  { key: 'philosophy', label: 'Philosophy & psychology' },
  { key: 'religion', label: 'Religion' },
  { key: 'social', label: 'Social sciences, law & economics' },
  { key: 'science', label: 'Science & mathematics' },
  { key: 'applied', label: 'Applied sciences, health & cooking' },
  { key: 'arts', label: 'Arts, music & sport' },
  { key: 'history', label: 'History, geography & biography' },
  { key: 'other', label: 'Other' },
  { key: 'unclassified', label: 'Not yet classified' },
] as const

export type Genre = (typeof GENRES)[number]['key']

/** A month with books: `YYYY-MM`, whether it is over, and how many. */
export type ReleaseMonth = { month: string; complete: boolean; total: number }

export type ReleaseBook = {
  id: string
  isbn: string
  title: string
  authors: string[]
  translators: string[]
  publisher: string | null
  place: string | null
  year: number | null
  genre: Genre
  link: string | null
  cover: string | null
  /** The National Library's own address, while the job hasn't published the cover yet. */
  bnCover?: string | null
}

/** The part of fetch this needs, so a test can bring its own. */
export type Fetcher = (url: string) => Promise<Response>

const MONTH = /^\d{4}-(0[1-9]|1[0-2])$/
const MONTH_NAMES = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December']

/** "November 2026"; "November 2026 (so far)" for the month in progress. */
export const monthLabel = (m: ReleaseMonth): string =>
  `${MONTH_NAMES[Number(m.month.slice(5)) - 1]} ${m.month.slice(0, 4)}${m.complete ? '' : ' (so far)'}`

const isObject = (v: unknown): v is Record<string, unknown> => typeof v === 'object' && v !== null && !Array.isArray(v)
const text = (v: unknown): string | null => (typeof v === 'string' && v.trim() !== '' ? v.trim() : null)
const texts = (v: unknown): string[] => (Array.isArray(v) ? v.flatMap((t) => text(t) ?? []) : [])

/** An address that is safe to show: https, or (for a link) the National Library's own http page. */
function address(v: unknown, link: boolean): string | null {
  if (typeof v !== 'string') return null
  try {
    const url = new URL(v)
    if (url.protocol === 'https:') return v
    return link && url.protocol === 'http:' && url.hostname === 'id.bnportugal.gov.pt' ? v : null
  } catch {
    return null
  }
}

function toBook(v: unknown): ReleaseBook | null {
  if (!isObject(v)) return null
  const [id, isbn, title] = [text(v.id), text(v.isbn), text(v.title)]
  if (id === null || isbn === null || title === null) return null
  return {
    id, isbn, title,
    authors: texts(v.authors),
    translators: texts(v.translators),
    publisher: text(v.publisher),
    place: text(v.place),
    year: typeof v.year === 'number' && Number.isInteger(v.year) ? v.year : null,
    genre: GENRES.find((g) => g.key === v.genre)?.key ?? 'other',
    link: address(v.link, true),
    cover: address(v.cover, false),
    bnCover: address(v.bnCover, false),
  }
}

/**
 * The National Library's cover, [width] pixels wide, through the wsrv.nl image proxy: the Library serves its images over
 * http only (its https address times out), which Safari won't show on an https page. Other addresses are left as they are.
 */
export function nationalLibraryCover(url: string, width: number): string {
  const u = new URL(url)
  if (u.hostname !== 'rnod.bnportugal.gov.pt') return url
  u.protocol = 'http:'
  return `https://wsrv.nl/?url=${encodeURIComponent(u.href)}&w=${String(width)}`
}

/**
 * The cover shown, in the list and on the book's page alike (one address: the image loads once): the published cover,
 * else the Library's; a Library address goes through the image proxy, 480 pixels wide. As Android's `shownCover`.
 */
export const shownCover = (b: ReleaseBook): string | null => {
  const c = b.cover ?? b.bnCover ?? null
  return c ? nationalLibraryCover(c, 480) : null
}

/** A list that hasn't answered by then counts as failed. */
const TIMEOUT_MS = 30_000

const browserFetch: Fetcher = (url) => fetch(url)

/**
 * New in Portugal's lists: each file is asked for once (a failure isn't remembered), and checked as it is read, so what
 * isn't right is left out rather than shown.
 */
export class ReleasesClient {
  private readonly files = new Map<string, Promise<unknown>>()
  /** The months still being added to, from the last index read. */
  private inProgress: string[] = []

  constructor(private readonly fetcher: Fetcher = browserFetch) {}

  /** The months with books, newest first. */
  months(): Promise<ReleaseMonth[]> {
    return this.once('index', (file) => {
      if (!Array.isArray(file.months)) throw new Error('not a list of months')
      const months = (file.months as unknown[])
        .flatMap((m): ReleaseMonth[] =>
          isObject(m) && typeof m.month === 'string' && MONTH.test(m.month) && typeof m.total === 'number' && m.total > 0
            ? [{ month: m.month, complete: m.complete !== false, total: m.total }]
            : [],
        )
        .sort((a, b) => (a.month < b.month ? 1 : -1))
      this.inProgress = months.filter((m) => !m.complete).map((m) => m.month)
      return months
    })
  }

  /**
   * Opening New books: the index and the month in progress are asked for again at their next use (what the nightly job
   * published since shows); past months stay. As Android's `ReleasesRepository.months(fresh = true)`.
   */
  refresh(): void {
    for (const name of ['index', ...this.inProgress]) this.files.delete(name)
  }

  /** A month's books. */
  books(month: string): Promise<ReleaseBook[]> {
    if (!MONTH.test(month)) return Promise.reject(new Error('not a month'))
    return this.once(month, (file) => {
      if (!Array.isArray(file.books)) throw new Error('not a list of books')
      const seen = new Set<string>()
      return (file.books as unknown[]).flatMap((v) => {
        const b = toBook(v)
        if (!b || seen.has(b.id)) return []
        seen.add(b.id)
        return [b]
      })
    })
  }

  private once<T>(name: string, read: (file: Record<string, unknown>) => T): Promise<T> {
    const known = this.files.get(name)
    if (known) return known as Promise<T>
    let timer: ReturnType<typeof setTimeout> | undefined
    const late = new Promise<never>((_, reject) => {
      timer = setTimeout(() => reject(new Error(`no answer for ${name}`)), TIMEOUT_MS)
    })
    const load = Promise.race([this.load(name), late])
      .finally(() => clearTimeout(timer))
      .then(read)
    this.files.set(name, load)
    load.catch(() => this.files.delete(name))
    return load
  }

  private async load(name: string): Promise<Record<string, unknown>> {
    const res = await this.fetcher(`${RELEASES_BASE}${name}.json`)
    if (!res.ok) throw new Error(`${String(res.status)} for ${name}`)
    const file: unknown = await res.json()
    if (!isObject(file)) throw new Error('not what it should be')
    return file
  }
}

let shared: ReleasesClient | null = null
/** The lists of this visit. */
export const releasesClient = (): ReleasesClient => (shared ??= new ReleasesClient())
