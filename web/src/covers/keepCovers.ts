import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { shrinkToJpeg, uploadCover } from './coverUpload'
import type { CoverStorage } from './storage'

const BN_HOST = 'rnod.bnportugal.gov.pt'
/** Where the releases job publishes New books covers; a month's covers go when the month does. */
const RELEASE_COVERS = 'https://marioruidacosta.github.io/MyBooks/releases/covers/'

/** The catalogues whose links stay, and which the community takes as they are (`allowed_cover_url`), the Library's aside. */
const CATALOGUES = /^https:\/\/(books\.google\.com|books\.googleusercontent\.com|covers\.openlibrary\.org)(\/|$)/i
/** The public copy of a reader's own photo, on this server. */
const READERS_COPY = /^https:\/\/[^/]+\/storage\/v1\/object\/public\/shared-covers\//i

/**
 * A cover link that may stop working or that the community can't show: the National Library's image server (its https
 * address fails), a New books cover (deleted after seven months), another reader's photo (gone when they stop sharing
 * it) and any other website's. Such covers are kept as the book's own photo (as on Android).
 */
export function isUnreliableCover(url: string | null): boolean {
  return url !== null && /^https?:\/\//i.test(url) && !CATALOGUES.test(url)
}

/**
 * Where to download [url] from: New books covers and readers' photos as they are, any other through the wsrv.nl proxy,
 * which also makes a JPEG of it (the Library answers only over http).
 */
export function keeperDownloadUrl(url: string): string {
  if (url.startsWith(RELEASE_COVERS) || READERS_COPY.test(url)) return url
  const address = isLibraryImage(url) ? `http://${url.replace(/^[a-z]+:\/\//i, '')}` : url
  return `https://wsrv.nl/?url=${encodeURIComponent(address)}&w=1000&output=jpg`
}

function isLibraryImage(url: string): boolean {
  try {
    return new URL(url).hostname === BN_HOST
  } catch {
    return false
  }
}

/** The image at [url] (through [keeperDownloadUrl]), or null when it doesn't answer with one. */
export async function fetchCoverImage(url: string): Promise<Blob | null> {
  try {
    const r = await fetch(keeperDownloadUrl(url))
    const type = r.headers.get('content-type') ?? ''
    if (!r.ok || !type.startsWith('image/')) return null
    const blob = await r.blob()
    return blob.size > 0 ? blob : null
  } catch {
    return null
  }
}

type Options = {
  fetchImage?: (url: string) => Promise<Blob | null>
  shrink?: (blob: Blob) => Promise<Blob>
  limit?: number
  /** The links already tried this session, each with its book: skipped, and every one tried is added (a failed one waits for the next start). */
  tried?: Set<string>
}

type Store = Pick<LibraryStore, 'books' | 'edit'>

/** The keeping going on; one at a time. */
let running: Promise<unknown> | null = null

/** Runs [work] as the one keeping going on. */
function alone<T>(work: () => Promise<T>): Promise<T> {
  const run = work().finally(() => {
    running = null
  })
  running = run
  return run
}

const triedKey = (book: Book) => `${book.id} ${book.coverUrl ?? ''}`

/** A copy in random order, so every waiting cover gets its turn over a few reloads. */
function shuffled<T>(items: T[]): T[] {
  const out = [...items]
  for (let i = out.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1))
    ;[out[i], out[j]] = [out[j], out[i]]
  }
  return out
}

/** Makes [book]'s cover link its own photo; whether it worked. */
async function keep(
  book: Book, store: Store, owner: string, storage: CoverStorage,
  { fetchImage = fetchCoverImage, shrink = (b) => shrinkToJpeg(b), tried }: Options,
): Promise<boolean> {
  tried?.add(triedKey(book))
  const link = book.coverUrl
  try {
    const image = await fetchImage(link as string)
    if (image === null) return false
    const jpeg = await shrink(image)
    // Not a change made by hand: it goes to the community only if the book is there already. And only while the cover is
    // still that link: it may be changed at any moment.
    const stillWanted = () => store.books().find((b) => b.id === book.id)?.coverUrl === link
    return await uploadCover(owner, book.id, jpeg, store, storage, { origin: 'bulk', stillWanted })
  } catch {
    // Left as a link: tried again after the next reload.
    return false
  }
}

/**
 * Turns up to [limit] unreliable cover links, picked at random so every one gets its turn, into own photos.
 * Each link is tried once per session ([tried]); a failed one waits for the next reload.
 * Resolves to how many were kept. A run while another is going does nothing.
 */
export async function keepCovers(store: Store, owner: string, storage: CoverStorage, options: Options = {}): Promise<number> {
  if (running) return 0
  const { limit = 20, tried } = options
  return alone(async () => {
    let kept = 0
    for (const book of shuffled(store.books().filter((b) => isUnreliableCover(b.coverUrl) && !tried?.has(triedKey(b)))).slice(0, limit)) {
      if (await keep(book, store, owner, storage, options)) kept++
    }
    return kept
  })
}

/** As [keepCovers], for the one book [id] whose cover was just set: at once, or right after the run going on. */
export async function keepCover(store: Store, owner: string, storage: CoverStorage, id: string, options: Options = {}): Promise<boolean> {
  while (running) await running.catch(() => undefined)
  const book = store.books().find((b) => b.id === id)
  if (!book || !isUnreliableCover(book.coverUrl) || options.tried?.has(triedKey(book))) return false
  return alone(() => keep(book, store, owner, storage, options))
}

/**
 * Keeps the covers of [store] while the site is open: some at the start and after each change, and a cover just set at
 * once. Returns the way to stop.
 */
export function keepCoversOf(
  store: Store & Pick<LibraryStore, 'onLocalChangeWithOrigin'>, owner: string, storage: CoverStorage, options: Omit<Options, 'tried'> = {},
): () => void {
  const mine = { ...options, tried: new Set<string>() }
  const run = () => void keepCovers(store, owner, storage, mine)
  run()
  return store.onLocalChangeWithOrigin((...change) => {
    const book = change[0] === 'books' ? change[2] : null
    // An import can bring hundreds of such links: they take their turn, a few at every start.
    if (book && change[3] !== 'import' && isUnreliableCover(book.coverUrl)) void keepCover(store, owner, storage, book.id, mine)
    else run()
  })
}
