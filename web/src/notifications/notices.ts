import type { BookSuggestion, CommunityNews, FeedEntry, Person } from '../community/model'
import { shownCover, type ReleaseBook } from '../releases/releasesClient'
import type { Book } from '../sync/model'
import { authorKey, findInLibrary, searchKey } from '../text/keys'

export type NoticeKind =
  | 'year-review' | 'suggestion' | 'friend-request' | 'request-accepted' | 'like' | 'friends-activity' | 'stalled' | 'favourite-author'

/** Where tapping a notice goes. */
export type NoticeTarget =
  | { to: 'year-review'; year: number }
  | { to: 'suggestions' }
  | { to: 'people' }
  | { to: 'person'; id: string }
  | { to: 'feed' }
  | { to: 'activity'; id: number }
  | { to: 'friends-day'; entryId: number }
  | { to: 'book'; id: string }
  | { to: 'releases'; month: string }

/** Who a notice is about (their avatar on the row), and which book (its cover); `id`: the library's copy, when it is one. */
export type NoticePerson = { name: string; avatarUrl: string | null }
export type NoticeBook = { id: string | null; title: string; authors: string; cover: string | null }

/** One row of the list; `at` in ms; `phone`: worth the app's phone notification (the webapp has none). */
export type Notice = {
  id: string; kind: NoticeKind; text: string; at: number; target: NoticeTarget; phone: boolean
  who: NoticePerson | null; book: NoticeBook | null
}

/** What notices are made from. `releases`: New in Portugal's books by month ("2026-11"). */
export type NoticeInputs = {
  library: Book[]
  suggestions: BookSuggestion[]
  requests: Person[]
  news: CommunityNews[]
  friendsFeed: FeedEntry[]
  me: string | null
  releases: Record<string, ReleaseBook[]>
  favouriteAuthors: string[]
}

/** A reading book's progress as last seen ("120", "40%", or "-" without either) and since when (ms). */
export type ProgressSeen = { value: string; since: number }

/** What one browser remembers, as the app's NoticeState. */
export type NoticeState = {
  firstSeen: Record<string, number>
  read: string[]
  progress: Record<string, ProgressSeen>
}

export const emptyState: NoticeState = { firstSeen: {}, read: [], progress: {} }

/** How long notices stay in the list, and how many at most; days without progress before a book is stalled. */
export const KEEP_DAYS = 7
export const MAX_NOTICES = 50
export const STALL_DAYS = 14
const DAY = 86_400_000

const personOf = (p: Person): NoticePerson => ({ name: p.displayName, avatarUrl: p.avatarUrl })
const bookOf = (title: string, authors: string, cover: string | null): NoticeBook => ({ id: null, title, authors, cover })
const libraryBook = (b: Book): NoticeBook => ({ id: b.id, title: b.title, authors: b.authors, cover: b.coverUrl })
/** A liked activity's book: one's own, so the library's copy with that title, when there is exactly one. */
const likedBook = (title: string, library: Book[]): NoticeBook => {
  const same = library.filter((b) => !b.deleted && searchKey(b.title) === searchKey(title))
  return same.length === 1 ? libraryBook(same[0]) : bookOf(title, '', null)
}

/** The row's text in pieces: the person's name (leading) and the book's title (in quotes, shown without) are bold. */
export function noticeParts(n: Pick<Notice, 'text' | 'who' | 'book'>): { text: string; strong: boolean }[] {
  const out: { text: string; strong: boolean }[] = []
  let rest = n.text
  if (n.who && rest.startsWith(n.who.name)) {
    out.push({ text: n.who.name, strong: true })
    rest = rest.slice(n.who.name.length)
  }
  const quoted = n.book ? `"${n.book.title}"` : null
  const at = quoted ? rest.indexOf(quoted) : -1
  if (n.book && quoted && at >= 0) {
    if (at > 0) out.push({ text: rest.slice(0, at), strong: false })
    out.push({ text: n.book.title, strong: true })
    rest = rest.slice(at + quoted.length)
  }
  if (rest) out.push({ text: rest, strong: false })
  return out
}

/** When, in words: "Just now", "5 minutes ago", "3 hours ago", "Yesterday", "4 days ago". As the app's. */
export function ago(at: number, now: number): string {
  const minutes = Math.floor((now - at) / 60_000)
  const plural = (n: number, unit: string) => `${String(n)} ${unit}${n === 1 ? '' : 's'} ago`
  if (minutes < 1) return 'Just now'
  if (minutes < 60) return plural(minutes, 'minute')
  if (minutes < 24 * 60) return plural(Math.floor(minutes / 60), 'hour')
  const days = Math.floor(minutes / (24 * 60))
  return days === 1 ? 'Yesterday' : plural(days, 'day')
}

const progressValue = (b: Book) => (b.currentPage !== null ? String(b.currentPage) : b.progressPercent !== null ? `${String(b.progressPercent)}%` : '-')

/** The reading books' progress: unchanged ones keep their time, changed or new ones start now; others are dropped. */
export function trackProgress(library: Book[], seen: Record<string, ProgressSeen>, now: number): Record<string, ProgressSeen> {
  const out: Record<string, ProgressSeen> = {}
  for (const b of library) {
    if (b.status !== 'READING' || b.deleted) continue
    const value = progressValue(b)
    const before = seen[b.id] as ProgressSeen | undefined
    out[b.id] = before?.value === value ? before : { value, since: now }
  }
  return out
}

/** [shown]'s first sightings recorded (kept times stay). */
export function remember(state: NoticeState, shown: Notice[], now: number): NoticeState {
  const firstSeen = { ...state.firstSeen }
  for (const n of shown) if (!(n.id in firstSeen)) firstSeen[n.id] = now
  return { ...state, firstSeen }
}

/** Without what is older than KEEP_DAYS, except what is still [produced] (a request still pending stays seen). */
export function trimmed(state: NoticeState, now: number, produced: Set<string> = new Set()): NoticeState {
  const firstSeen = Object.fromEntries(Object.entries(state.firstSeen).filter(([id, t]) => produced.has(id) || now - t <= KEEP_DAYS * DAY))
  return { ...state, firstSeen, read: state.read.filter((id) => id in firstSeen) }
}

/** "2026-12-06" in [timeZone] (the browser's when not given). */
function localDay(ms: number, timeZone?: string): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone, year: 'numeric', month: '2-digit', day: '2-digit' }).format(ms)
}

const names = (list: string[]) =>
  list.length === 1 ? list[0] : list.length === 2 ? `${list[0]} and ${list[1]}` : `${list[0]}, ${list[1]} and ${String(list.length - 2)} more`

/** The bell's list: newest first, the last KEEP_DAYS days, at most MAX_NOTICES. The same rules as the app's. */
export function notices(inputs: NoticeInputs, state: NoticeState, now: number, opts: { timeZone?: string } = {}): Notice[] {
  return shown(allNotices(inputs, state, now, opts), now)
}

/** [all]'s newest first, the last KEEP_DAYS days, at most MAX_NOTICES. */
export function shown(all: Notice[], now: number): Notice[] {
  return all
    .filter((n) => now - n.at <= KEEP_DAYS * DAY)
    .sort((a, b) => b.at - a.at || (a.id < b.id ? -1 : a.id > b.id ? 1 : 0))
    .slice(0, MAX_NOTICES)
}

/** Every notice the inputs make, however old, in no order. */
export function allNotices(inputs: NoticeInputs, state: NoticeState, now: number, opts: { timeZone?: string } = {}): Notice[] {
  const out: Notice[] = []
  const add = (id: string, kind: NoticeKind, text: string, at: number | null, target: NoticeTarget, phone: boolean,
    who: NoticePerson | null = null, book: NoticeBook | null = null) => {
    out.push({ id, kind, text, at: at ?? state.firstSeen[id] ?? now, target, phone, who, book })
  }

  const today = localDay(now, opts.timeZone)
  const year = Number(today.slice(0, 4))
  if (today.slice(5, 7) === '12' && Number(today.slice(8)) >= 25 &&
    inputs.library.some((b) => !b.deleted && b.status === 'READ' && b.dateRead !== null && localDay(b.dateRead, opts.timeZone).startsWith(`${String(year)}-`))) {
    add(`year:${String(year)}`, 'year-review', `Your ${String(year)} in review is ready`, null, { to: 'year-review', year }, true)
  }

  for (const s of inputs.suggestions) {
    add(`suggestion:${String(s.id)}`, 'suggestion', `${s.sender.displayName} suggested "${s.book.title}"`, s.createdAt, { to: 'suggestions' }, false,
      personOf(s.sender), bookOf(s.book.title, s.book.authors, s.book.coverUrl))
  }
  for (const p of inputs.requests) add(`request:${p.id}`, 'friend-request', `${p.displayName} wants to be friends`, null, { to: 'people' }, true, personOf(p))
  for (const n of inputs.news) {
    if (n.kind === 'accepted') {
      add(`accepted:${n.person.id}`, 'request-accepted', `${n.person.displayName} accepted your friend request`, n.at, { to: 'person', id: n.person.id }, true, personOf(n.person))
    } else {
      const what = n.reviewYear !== null ? `your ${String(n.reviewYear)} in review` : n.title !== null ? `your activity on "${n.title}"` : 'your activity'
      const target: NoticeTarget = n.activityId !== null ? { to: 'activity', id: n.activityId } : { to: 'feed' }
      add(`like:${String(n.activityId)}:${n.person.id}`, 'like', `${n.person.displayName} liked ${what}`, n.at, target, true,
        personOf(n.person), n.title !== null ? likedBook(n.title, inputs.library) : null)
    }
  }

  const byDay = new Map<string, FeedEntry[]>()
  for (const e of [...inputs.friendsFeed].filter((x) => x.actor.id !== inputs.me).sort((a, b) => b.createdAt - a.createdAt)) {
    const day = localDay(e.createdAt, opts.timeZone)
    byDay.set(day, [...(byDay.get(day) ?? []), e])
  }
  for (const [day, entries] of byDay) {
    const actors = [...new Set(entries.map((e) => e.actor.displayName))]
    const who = actors.length <= 2 ? actors.join(' and ') : `${actors[0]} and ${String(actors.length - 1)} others`
    const count = entries.length === 1 ? '1 update' : `${String(entries.length)} updates`
    add(`friends:${day}`, 'friends-activity', `${who}: ${count}`, entries[0].createdAt, { to: 'friends-day', entryId: entries[0].id }, false, personOf(entries[0].actor))
  }

  for (const b of inputs.library) {
    const seen = state.progress[b.id] as ProgressSeen | undefined
    if (!seen || b.deleted || b.status !== 'READING' || now - seen.since < STALL_DAYS * DAY) continue
    const days = Math.floor((now - seen.since) / DAY)
    add(`stalled:${b.id}:${String(Math.floor(seen.since / DAY))}`, 'stalled', `No progress on "${b.title}" for ${String(days)} days`,
      seen.since + STALL_DAYS * DAY, { to: 'book', id: b.id }, true, null, libraryBook(b))
  }

  const favourites = new Map(inputs.favouriteAuthors.map((a) => [authorKey(a), a]))
  if (favourites.size > 0) {
    const library = inputs.library.filter((b) => !b.deleted)
    for (const [month, books] of Object.entries(inputs.releases)) {
      const matched: string[] = []
      let first: ReleaseBook | null = null
      for (const b of books) {
        if (findInLibrary({ isbn: b.isbn || null, title: b.title, authors: b.authors.join(', ') }, library)) continue
        const who = b.authors.map((a) => favourites.get(authorKey(a))).find((x) => x !== undefined)
        if (who !== undefined) {
          matched.push(who)
          first ??= b
        }
      }
      if (matched.length === 0) continue
      const counts = new Map<string, number>()
      for (const m of matched) counts.set(m, (counts.get(m) ?? 0) + 1)
      const ranked = [...counts.entries()]
        .sort((a, b) => b[1] - a[1] || (searchKey(a[0]) < searchKey(b[0]) ? -1 : searchKey(a[0]) > searchKey(b[0]) ? 1 : 0))
        .map(([name]) => name)
      const what = matched.length === 1 ? '1 new book' : `${String(matched.length)} new books`
      add(`authors:${month}`, 'favourite-author', `${what} by ${names(ranked)}`, null, { to: 'releases', month }, true, null,
        first && bookOf(first.title, first.authors.join(', '), shownCover(first)))
    }
  }

  return out
}
