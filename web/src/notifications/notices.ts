import type { BookSuggestion, CommunityNews, FeedEntry, Person } from '../community/model'
import type { ClubNews } from '../clubs/model'
import { publisherName } from '../releases/releases'
import { shownCover, type ReleaseBook } from '../releases/releasesClient'
import type { Book } from '../sync/model'
import { authorKey, libraryIndex, publisherMatchKey, searchKey } from '../text/keys'

export type NoticeKind =
  | 'year-review' | 'suggestion' | 'friend-request' | 'request-accepted' | 'like' | 'friends-activity' | 'stalled' | 'lent' | 'favourite-author'
  | 'favourite-publisher' | 'edition' | 'club-invite' | 'club-suggested' | 'club-started'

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
  /** One book of New in Portugal. */
  | { to: 'release'; month: string; id: string }
  /** Book clubs, where an invitation is answered. */
  | { to: 'clubs' }
  | { to: 'club'; id: number }

/** Who a notice is about (their avatar on the row), and which book (its cover); `id`: the library's copy, when it is one. */
export type NoticePerson = { name: string; avatarUrl: string | null }
export type NoticeBook = { id: string | null; title: string; authors: string; cover: string | null }

/** One row of the list; `at` in ms; `phone`: worth the app's phone notification (the webapp has none). */
export type Notice = {
  id: string; kind: NoticeKind; text: string; at: number; target: NoticeTarget; phone: boolean
  who: NoticePerson | null; book: NoticeBook | null
  /** The name of the book club it is about. */
  club?: string
}

/** What notices are made from. `releases`: New in Portugal's books by month ("2026-11"). */
export type NoticeInputs = {
  library: Book[]
  /** Every book, and a Read copy of it for each earlier reading; left out, [library]. */
  readings?: Book[]
  suggestions: BookSuggestion[]
  requests: Person[]
  news: CommunityNews[]
  clubNews: ClubNews[]
  friendsFeed: FeedEntry[]
  me: string | null
  releases: Record<string, ReleaseBook[]>
  favouriteAuthors: string[]
  favouritePublishers: string[]
  /** After how many days a lent book is asked about; null: never. */
  lentDays: number | null
}

/** A reading book's progress as last seen ("120", "40%", or "-" without either) and since when (ms). */
export type ProgressSeen = { value: string; since: number }

/** What one browser remembers, as the app's NoticeState. */
export type NoticeState = {
  firstSeen: Record<string, number>
  read: string[]
  progress: Record<string, ProgressSeen>
  /** When "Remind me later" was chosen for a lent book (ms). */
  later: Record<string, number>
}

export const emptyState: NoticeState = { firstSeen: {}, read: [], progress: {}, later: {} }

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

/** The row's text in pieces: the person's or the club's name (leading), the book's title (in quotes, shown without) and the club's name (last) are bold. */
export function noticeParts(n: Pick<Notice, 'text' | 'who' | 'book' | 'club'>): { text: string; strong: boolean }[] {
  const out: { text: string; strong: boolean }[] = []
  let rest = n.text
  const first = n.who?.name ?? n.club
  if (first !== undefined && rest.startsWith(first)) {
    out.push({ text: first, strong: true })
    rest = rest.slice(first.length)
  }
  const quoted = n.book ? `"${n.book.title}"` : null
  const at = quoted ? rest.indexOf(quoted) : -1
  if (n.book && quoted && at >= 0) {
    if (at > 0) out.push({ text: rest.slice(0, at), strong: false })
    out.push({ text: n.book.title, strong: true })
    rest = rest.slice(at + quoted.length)
  }
  const last = n.club !== undefined && rest.endsWith(n.club) ? n.club : ''
  if (rest.length > last.length) out.push({ text: rest.slice(0, rest.length - last.length), strong: false })
  if (last) out.push({ text: last, strong: true })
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

/** [later] without the books back home, or lent again since. */
export function trackLater(library: Book[], later: Record<string, number>): Record<string, number> {
  const lent = new Map(library.filter((b) => !b.deleted && b.lentTo !== null).map((b) => [b.id, b.lentOn ?? Infinity]))
  return Object.fromEntries(Object.entries(later).filter(([id, at]) => at >= (lent.get(id) ?? Infinity)))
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

/** A listed book, and the favourite it is by or from. */
type Found = { book: ReleaseBook; name: string }

/**
 * Whether [listed] is another edition than the library's [copies] of it, whose ISBNs it doesn't have. When no copy has
 * an ISBN to tell by, only a later year than every copy's says so.
 */
const isNewEdition = (listed: ReleaseBook, copies: Book[]): boolean =>
  copies.length > 0 &&
  (copies.some((c) => c.isbn !== null) || copies.every((c) => listed.year !== null && c.publishedYear !== null && listed.year > c.publishedYear))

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
    who: NoticePerson | null = null, book: NoticeBook | null = null, club?: string) => {
    out.push({ id, kind, text, at: at ?? state.firstSeen[id] ?? now, target, phone, who, book, club })
  }

  const today = localDay(now, opts.timeZone)
  const year = Number(today.slice(0, 4))
  if (today.slice(5, 7) === '12' && Number(today.slice(8)) >= 25 &&
    (inputs.readings ?? inputs.library).some((b) => !b.deleted && b.status === 'READ' && b.dateRead !== null && localDay(b.dateRead, opts.timeZone).startsWith(`${String(year)}-`))) {
    add(`year:${String(year)}`, 'year-review', `Your ${String(year)} in review is ready`, null, { to: 'year-review', year }, true)
  }

  for (const s of inputs.suggestions) {
    add(`suggestion:${String(s.id)}`, 'suggestion', `${s.sender.displayName} suggested "${s.book.title}"`, s.createdAt, { to: 'suggestions' }, false,
      personOf(s.sender), bookOf(s.book.title, s.book.authors, s.book.coverUrl))
  }
  for (const p of inputs.requests) add(`request:${p.id}`, 'friend-request', `${p.displayName} wants to be friends`, null, { to: 'people' }, true, personOf(p))
  for (const n of inputs.news) {
    if (n.kind === 'accepted') {
      add(`accepted:${n.person.id}`, 'request-accepted', `${n.person.displayName} ${n.fromLink ? 'is your friend now, from your link' : 'accepted your friend request'}`, n.at, { to: 'person', id: n.person.id }, true, personOf(n.person))
    } else {
      const what = n.reviewYear !== null ? `your ${String(n.reviewYear)} in review`
        : n.activityKind === 'brainshelf_day' ? 'your Brainshelf result'
          : n.title !== null ? `your activity on "${n.title}"` : 'your activity'
      const target: NoticeTarget = n.activityId !== null ? { to: 'activity', id: n.activityId } : { to: 'feed' }
      add(`like:${String(n.activityId)}:${n.person.id}`, 'like', `${n.person.displayName} liked ${what}`, n.at, target, true,
        personOf(n.person), n.title !== null ? likedBook(n.title, inputs.library) : null)
    }
  }

  for (const n of inputs.clubNews) {
    const book = n.book && bookOf(n.book.title, n.book.authors, n.book.coverUrl)
    const club: NoticeTarget = { to: 'club', id: n.club }
    if (n.kind === 'invited') {
      add(`club-invite:${String(n.club)}:${String(n.at)}`, 'club-invite', n.person ? `${n.person.name} invited you to ${n.clubName}` : `You're invited to ${n.clubName}`,
        n.at, { to: 'clubs' }, true, n.person, null, n.clubName)
    } else if (n.book && n.kind === 'started') {
      add(`club-started:${String(n.book.id)}:${String(n.at)}`, 'club-started', `${n.clubName} started "${n.book.title}"`, n.at, club, true, null, book, n.clubName)
    } else if (n.book && n.person) {
      // One suggestion is told once, also when it was read for a while and put off.
      add(`club-suggested:${String(n.book.id)}`, 'club-suggested', `${n.person.name} suggested "${n.book.title}" in ${n.clubName}`, n.at, club, true, n.person, book, n.clubName)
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

  if (inputs.lentDays !== null) {
    for (const b of inputs.library) {
      if (b.deleted || b.lentTo === null || b.lentOn === null) continue
      const later = state.later[b.id] as number | undefined
      if (now - Math.max(b.lentOn, later ?? b.lentOn) < inputs.lentDays * DAY) continue
      const id = `lent:${b.id}:${String(Math.floor(b.lentOn / DAY))}${later === undefined ? '' : `:${String(Math.floor(later / DAY))}`}`
      // Dated when first seen, not when it fell due: a book lent long before is asked about too.
      add(id, 'lent', `${b.lentTo} has had "${b.title}" for ${String(Math.floor((now - b.lentOn) / DAY))} days`, null, { to: 'book', id: b.id }, true,
        null, libraryBook(b))
    }
  }

  const authors = new Map(inputs.favouriteAuthors.map((a) => [authorKey(a), a]))
  const publishers = new Map(inputs.favouritePublishers.map((p) => [publisherMatchKey(p), p]))
  const index = libraryIndex(inputs.library.filter((b) => !b.deleted))
  for (const [month, books] of Object.entries(inputs.releases)) {
    const byAuthor: Found[] = []
    const fromPublisher: Found[] = []
    const editions = new Set<string>()
    for (const b of books) {
      const isbn = b.isbn.trim() === '' ? null : b.isbn
      const by = b.authors.join(', ')
      const publisher = publisherName(b)
      if (index.contains({ isbn, title: b.title, authors: by })) {
        const copies = index.copies(b.title, by)
        if (isbn !== null && !index.hasIsbn(isbn) && !editions.has(isbn) && isNewEdition(b, copies)) {
          editions.add(isbn)
          const [copy] = copies
          const cover = shownCover(b)
          add(`edition:${isbn}`, 'edition', `New edition of "${copy.title}"${publisher === null ? '' : ` · ${publisher}`}`, null,
            { to: 'release', month, id: b.id }, true, null, cover === null ? libraryBook(copy) : bookOf(copy.title, copy.authors, cover))
        }
        continue
      }
      const author = b.authors.map((a) => authors.get(authorKey(a))).find((x) => x !== undefined)
      const favourite = publisher === null ? undefined : publishers.get(publisherMatchKey(publisher))
      // A book of both is told under its author.
      if (author !== undefined) byAuthor.push({ book: b, name: author })
      else if (favourite !== undefined) fromPublisher.push({ book: b, name: favourite })
    }
    /** One row for the month's [found] books, naming those with most books first. */
    const addFound = (id: string, kind: NoticeKind, word: string, found: Found[]) => {
      if (found.length === 0) return
      const counts = new Map<string, number>()
      for (const f of found) counts.set(f.name, (counts.get(f.name) ?? 0) + 1)
      const ranked = [...counts.entries()]
        .sort((a, b) => b[1] - a[1] || (searchKey(a[0]) < searchKey(b[0]) ? -1 : searchKey(a[0]) > searchKey(b[0]) ? 1 : 0))
        .map(([name]) => name)
      const count = found.length === 1 ? '1 new book' : `${String(found.length)} new books`
      const first = found[0].book
      add(`${id}:${month}`, kind, `${count} ${word} ${names(ranked)}`, null, { to: 'releases', month }, true, null,
        bookOf(first.title, first.authors.join(', '), shownCover(first)))
    }
    addFound('authors', 'favourite-author', 'by', byAuthor)
    addFound('publishers', 'favourite-publisher', 'from', fromPublisher)
  }

  return out
}
