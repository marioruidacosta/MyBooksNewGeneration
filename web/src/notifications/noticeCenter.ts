import type { ClubsApi } from '../clubs/api'
import type { CommunityApi } from '../community/api'
import type { ReleaseBook, ReleasesClient } from '../releases/releasesClient'
import { everyReading } from '../readings/keep'
import type { LibraryStore } from '../sync/store'
import { favouriteAuthors } from './favouriteAuthors'
import { favouritePublishers } from './favouritePublishers'
import { lentDays } from './lentReminder'
import { allNotices, emptyState, KEEP_DAYS, remember, shown, trackLater, trackProgress, trimmed, type Notice, type NoticeInputs, type NoticeState } from './notices'

/** Where one browser keeps its NoticeState; localStorage in real life. */
export type NoticeStorage = { get: () => string | null; set: (value: string) => void }

const KEY = 'libravio.notices'
export const browserStorage: NoticeStorage = {
  get: () => {
    try {
      return localStorage.getItem(KEY)
    } catch {
      return null
    }
  },
  set: (value) => {
    try {
      localStorage.setItem(KEY, value)
    } catch {
      // A private window: the bell then forgets what was read.
    }
  },
}

export function loadState(storage: NoticeStorage): NoticeState {
  try {
    const s = JSON.parse(storage.get() ?? 'null') as Partial<NoticeState> | null
    if (!s || typeof s !== 'object') return emptyState
    return { firstSeen: s.firstSeen ?? {}, read: Array.isArray(s.read) ? s.read : [], progress: s.progress ?? {}, later: s.later ?? {} }
  } catch {
    return emptyState
  }
}

/** The list from fresh inputs, recording first sightings and reading progress, as the app's NoticeCenter. */
export function refreshNotices(inputs: NoticeInputs, storage: NoticeStorage, now: number, opts: { timeZone?: string } = {}): Notice[] {
  const before = loadState(storage)
  const tracked = { ...before, progress: trackProgress(inputs.library, before.progress, now), later: trackLater(inputs.library, before.later) }
  const all = allNotices(inputs, tracked, now, opts)
  storage.set(JSON.stringify(trimmed(remember(tracked, all, now), now, new Set(all.map((n) => n.id)))))
  return shown(all, now)
}

export function markRead(storage: NoticeStorage, ids: string[]) {
  const state = loadState(storage)
  storage.set(JSON.stringify({ ...state, read: [...new Set([...state.read, ...ids])] }))
}

/** "Remind me later" on a lent book's notice: it comes back after as many days again. */
export function remindLater(storage: NoticeStorage, bookId: string, now: number) {
  const state = loadState(storage)
  storage.set(JSON.stringify({ ...state, later: { ...state.later, [bookId]: now } }))
}

const orElse = async <T,>(empty: T, load: () => Promise<T>): Promise<T> => {
  try {
    return await load()
  } catch {
    return empty
  }
}

/** New in Portugal's newest finished month, or null while there is none. */
export async function latestFinished(client: ReleasesClient): Promise<{ month: string; books: ReleaseBook[] } | null> {
  const month = (await client.months()).filter((m) => m.complete).map((m) => m.month).sort().pop()
  return month === undefined ? null : { month, books: await client.books(month) }
}

/**
 * What the notices are made from. Without [api] (signed out of the community) only the library's own. Each source
 * that fails (offline) counts as empty. New in Portugal: its newest finished month,
 * when there are books or favourites to compare it with, as the app reads it.
 */
export async function gatherInputs(
  store: Pick<LibraryStore, 'books' | 'pref'>, api: CommunityApi | null, me: string | null, releases: ReleasesClient | null, now: number,
  clubs: Pick<ClubsApi, 'news'> | null = null,
): Promise<NoticeInputs> {
  const library = store.books()
  const authors = favouriteAuthors(store)
  const publishers = favouritePublishers(store)
  const wanted = library.some((b) => !b.deleted) || authors.length > 0 || publishers.length > 0
  const since = now - KEEP_DAYS * 86_400_000
  const [suggestions, requests, news, clubNews, feed, latest] = await Promise.all([
    api ? orElse([], () => api.bookSuggestions()) : [],
    api ? orElse([], () => api.incomingRequests()) : [],
    api ? orElse([], () => api.communityNews(since)) : [],
    clubs ? orElse([], () => clubs.news(since)) : [],
    api ? orElse([], async () => (await api.feed('friends')).entries) : [],
    wanted && releases ? orElse({}, async () => {
      const found = await latestFinished(releases)
      return found ? { [found.month]: found.books } : {}
    }) : {},
  ])
  return {
    library: store.books(), readings: everyReading(store), suggestions, requests, news, clubNews, friendsFeed: feed, me: api ? me : null, releases: latest, favouriteAuthors: authors,
    favouritePublishers: publishers, lentDays: lentDays(store),
  }
}
