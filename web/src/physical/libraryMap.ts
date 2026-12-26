import type { Book } from '../sync/model'
import { authorKey, firstAuthor } from '../text/keys'
import { byRoom, onShelf, shelfLabel, type Bookcase, type ShelfPlace } from './model'

/** What the Network and Sunburst views draw, worked out apart from the drawing. The app's LibraryMap.kt does the same. */
export type Placed = { book: Book; place: ShelfPlace }

/** The paper books on a shelf that exists: by room, bookcase, column and shelf, then left to right. */
export function placedBooks(books: Book[], cases: Bookcase[]): Placed[] {
  return byRoom(cases).flatMap(([, list]) => list).flatMap((bookcase) =>
    bookcase.columns.flatMap((c, column) =>
      c.shelves.flatMap((shelfId, shelf) => {
        const label = shelfLabel(column, shelf)
        const place = { bookcase, column, shelf, shelfId, label, location: `${bookcase.room} › ${bookcase.name} › Shelf ${label}` }
        return onShelf(books, shelfId).map((book) => ({ book, place }))
      })))
}

const NO_TAG = 'No tag'
const NO_AUTHOR = 'Unknown author'

// ---------- Network ----------

/** A book, or a circle for the tag or author that two or more books share. */
export type Dot = {
  key: string
  kind: 'book' | 'tag' | 'author'
  name: string
  placed: Placed | null
  near: Dot[]
  r: number
  /** How hard it pushes the others away. */
  push: number
  x: number
  y: number
  vx: number
  vy: number
  /** Where a finger holds it. */
  held: [number, number] | null
}
export type Link = { book: Dot; hub: Dot; length: number; strength: number; share: number }
/** [alone]: how many books share neither tag nor first author. [heat]: from 1 to 0 as the drawing settles. */
export type Network = { nodes: Dot[]; links: Link[]; alone: number; heat: number }

const COOL = 0.978
const SETTLED = 0.012

/** The books and what links them: their tags and first author (the others are mostly translators). */
export function network(placed: Placed[], showAlone: boolean): Network {
  const dot = (key: string, kind: Dot['kind'], name: string, r: number, push: number): Dot =>
    ({ key, kind, name, placed: null, near: [], r, push, x: 0, y: 0, vx: 0, vy: 0, held: null })
  const hubs = new Map<string, Dot>()
  const add = (kind: 'tag' | 'author', keysOf: (b: Book) => [string, string][]) => {
    const groups = new Map<string, { name: string; count: number }>()
    for (const { book } of placed) {
      for (const [key, name] of new Map(keysOf(book))) {
        const g = groups.get(key)
        if (g) g.count++
        else groups.set(key, { name, count: 1 })
      }
    }
    for (const [key, g] of [...groups].filter(([, v]) => v.count > 1).sort(([, a], [, b]) => b.count - a.count)) {
      const root = Math.sqrt(g.count)
      hubs.set(`${kind}:${key}`, kind === 'tag'
        ? dot(`tag:${key}`, 'tag', g.name, 9 + root * 2.2, -2600)
        : dot(`author:${key}`, 'author', g.name, 5 + root * 2.6, -260))
    }
  }
  const tags = (b: Book): [string, string][] => b.tags.map((t) => [t, t])
  const author = (b: Book): [string, string][] => {
    const name = firstAuthor(b.authors)
    return name === '' ? [] : [[authorKey(name) || name, name]]
  }
  add('tag', tags)
  add('author', author)
  const nodes = [...hubs.values()]
  const links: Link[] = []
  let alone = 0
  for (const p of placed) {
    const near = [
      ...new Set([...tags(p.book).map(([k]) => hubs.get(`tag:${k}`)), ...author(p.book).map(([k]) => hubs.get(`author:${k}`))]),
    ].filter((h): h is Dot => h !== undefined)
    if (near.length === 0) {
      alone++
      if (!showAlone) continue
    }
    const node = { ...dot(`book:${p.book.id}`, 'book', p.book.title, 10, near.length === 0 ? -14 : -34), placed: p, near }
    nodes.push(node)
    for (const hub of near) {
      hub.near.push(node)
      links.push({ book: node, hub, length: 0, strength: 0, share: 0 })
    }
  }
  // A spiral to start from, so the same library always settles the same way.
  nodes.forEach((n, i) => {
    const r = 11 * Math.sqrt(i + 0.5)
    const a = i * Math.PI * (3 - Math.sqrt(5))
    n.x = r * Math.cos(a)
    n.y = r * Math.sin(a)
  })
  for (const l of links) {
    const isTag = l.hub.kind === 'tag'
    l.length = isTag ? 40 + l.hub.near.length * 0.9 : 20 + l.hub.near.length * 1.7
    l.share = l.book.near.length / (l.book.near.length + l.hub.near.length)
    // An author holds a book closer than a tag does.
    const loose = isTag && l.book.near.some((h) => h.kind === 'author') ? 0.3 : 1
    l.strength = loose / Math.min(l.book.near.length, l.hub.near.length)
  }
  return { nodes, links, alone, heat: 1 }
}

export const isSettled = (net: Network) => net.heat <= SETTLED

/** One step: links pull, everything pushes everything else away, and all lean to the middle (more from the sides when [narrow]). */
export function tick(net: Network, narrow: boolean) {
  const { nodes, links } = net
  net.heat *= COOL
  const heat = net.heat
  for (const { book: s, hub: t, length, strength, share } of links) {
    const dx = t.x + t.vx - s.x - s.vx
    const dy = t.y + t.vy - s.y - s.vy
    const d = Math.hypot(dx, dy) || 1
    const f = ((d - length) / d) * heat * strength
    t.vx -= dx * f * share
    t.vy -= dy * f * share
    s.vx += dx * f * (1 - share)
    s.vy += dy * f * (1 - share)
  }
  for (let i = 0; i < nodes.length; i++) {
    const a = nodes[i]
    for (let j = i + 1; j < nodes.length; j++) {
      const b = nodes[j]
      const dx = b.x - a.x
      const dy = b.y - a.y
      const q = Math.max(30, dx * dx + dy * dy)
      if (q > 360000) continue
      const w = heat / q
      a.vx += dx * b.push * w
      a.vy += dy * b.push * w
      b.vx -= dx * a.push * w
      b.vy -= dy * a.push * w
      const need = a.r + b.r + 4
      if (q < need * need) {
        const d = Math.sqrt(q)
        const f = ((need - d) / d) * 0.35
        a.vx -= dx * f
        a.vy -= dy * f
        b.vx += dx * f
        b.vy += dy * f
      }
    }
  }
  for (const n of nodes) {
    n.vx = (n.vx - n.x * 0.045 * heat * (narrow ? 1.35 : 0.8)) * 0.6
    n.vy = (n.vy - n.y * 0.045 * heat) * 0.6
    if (n.held) {
      [n.x, n.y] = n.held
      n.vx = 0
      n.vy = 0
    } else {
      n.x += n.vx
      n.y += n.vy
    }
  }
}

/** Steps until it settles, for at most [ms] milliseconds. */
export function settle(net: Network, narrow: boolean, ms = Infinity) {
  const start = performance.now()
  while (!isSettled(net) && performance.now() - start < ms) tick(net, narrow)
}

/** The book or circle at that point of the drawing, at most [slack] from its edge. */
export function hitDot(net: Network, x: number, y: number, slack: number): Dot | null {
  let best: Dot | null = null
  let nearest = slack
  for (const n of net.nodes) {
    const d = Math.hypot(n.x - x, n.y - y) - n.r
    if (d < nearest) {
      nearest = d
      best = n
    }
  }
  return best
}

// ---------- Sunburst ----------

export type SunburstBy = 'place' | 'tag'
/** A slice of the rings: [start] to [end] of a turn, clockwise from twelve o'clock. [say] is its name in full. */
export type Slice = {
  key: string
  name: string
  say: string
  placed: Placed | null
  kids: Slice[]
  up: Slice | null
  count: number
  start: number
  end: number
}

function group(items: Placed[], keyOf: (p: Placed) => [string, string]): { key: string; name: string; items: Placed[] }[] {
  const groups = new Map<string, { key: string; name: string; items: Placed[] }>()
  for (const p of items) {
    const [key, name] = keyOf(p)
    const g = groups.get(key)
    if (g) g.items.push(p)
    else groups.set(key, { key, name, items: [p] })
  }
  return [...groups.values()]
}

/** The library as rings: bookcase, column, shelf, books; or tag, author, books. */
export function sunburst(placed: Placed[], by: SunburstBy): Slice {
  const slice = (key: string, name: string, say: string, kids: Slice[], p: Placed | null = null): Slice =>
    ({ key, name, say, placed: p, kids, up: null, count: p ? 1 : kids.reduce((sum, k) => sum + k.count, 0), start: 0, end: 1 })
  const leaves = (items: Placed[]) => items.map((p) => slice(`book:${p.book.id}`, p.book.title, p.book.title, [], p))
  let root: Slice
  if (by === 'place') {
    const cases = group(placed, (p) => [p.place.bookcase.id, p.place.bookcase.name]).map((c) =>
      slice(`case:${c.key}`, c.name, c.name, group(c.items, (p) => [`${c.key}:${String(p.place.column)}`, p.place.label.charAt(0)]).map((column) =>
        slice(`column:${column.key}`, column.name, `Column ${column.name}`, group(column.items, (p) => [p.place.shelfId, p.place.label]).map((s) =>
          slice(`shelf:${s.key}`, s.name, `Shelf ${s.name}`, leaves(s.items)))))))
    root = cases.length === 1 ? cases[0] : slice('home', 'Home', 'Home', cases)
  } else {
    const bySize = (a: { items: Placed[] }, b: { items: Placed[] }) => b.items.length - a.items.length
    const tags = group(placed, (p) => (p.book.tags.length > 0 ? [`t:${p.book.tags[0]}`, p.book.tags[0]] : ['', NO_TAG]))
      .sort((a, b) => Number(a.key === '') - Number(b.key === '') || bySize(a, b))
    root = slice('tags', 'Tags', 'Tags', tags.map((t) =>
      slice(`tag:${t.key}`, t.name, t.name, group(t.items, (p) => {
        const name = firstAuthor(p.book.authors)
        return name === '' ? ['', NO_AUTHOR] : [authorKey(name) || name, name]
      }).sort(bySize).map((a) => slice(`tag:${t.key}|${a.key}`, a.name, a.name, leaves(a.items))))))
  }
  const lay = (s: Slice) => {
    let from = s.start
    for (const k of s.kids) {
      k.up = s
      k.start = from
      from += k.count / root.count
      k.end = from
      lay(k)
    }
  }
  lay(root)
  return root
}

/** How many rings there are around [s]. */
export const rings = (s: Slice): number => (s.kids.length === 0 ? 0 : 1 + rings(s.kids[0]))

export function* slicesOf(s: Slice): Generator<Slice> {
  yield s
  for (const k of s.kids) yield* slicesOf(k)
}

export const findSlice = (root: Slice, key: string | null): Slice | null => {
  for (const s of slicesOf(root)) if (s.key === key) return s
  return null
}

/** The edges of the rings, from the centre's edge to [radius]. Tag names are long, so theirs is the widest ring. */
export function ringEdges(at: Slice, by: SunburstBy, radius: number): number[] {
  const inner = radius * 0.26
  const count = rings(at)
  const parts = by === 'tag' && count === 3 ? [0, 0.6, 0.78, 1] : Array.from({ length: count + 1 }, (_, i) => i / count)
  return parts.map((p) => inner + (radius - inner) * p)
}

/** The slice at ([dx], [dy]) from the centre while [at] is open; [at] itself in the middle. */
export function hitSlice(at: Slice, by: SunburstBy, radius: number, dx: number, dy: number): Slice | null {
  const edges = ringEdges(at, by, radius)
  const r = Math.hypot(dx, dy)
  if (r < edges[0]) return at
  if (r > radius) return null
  const level = Math.max(1, edges.findIndex((e) => r <= e))
  const turn = (Math.atan2(dy, dx) / (Math.PI * 2) + 1.25) % 1
  const where = at.start + turn * (at.end - at.start)
  let found: Slice | undefined = at
  for (let i = 0; i < level && found; i++) found = found.kids.find((k) => where < k.end) ?? found.kids.at(-1)
  return found ?? null
}

/** [name] in [room]: cut with "…" when too long, on two lines when it can ([two]); nothing when too little would show. */
export function labelLines(name: string, room: number, two: boolean, width: (text: string) => number): string[] {
  const cut = (text: string) => {
    let t = text
    while (t.length > 2 && width(t) > room) t = `${t.replace(/…$/, '').slice(0, -1).trimEnd()}…`
    return t === text || t.length > 4 ? t : ''
  }
  // "PortugueseClassics" can break before its capital.
  const words = name.replace(/(\p{Ll})(\p{Lu})/gu, '$1 $2').split(' ')
  if (!two || words.length < 2 || width(name) <= room) return [cut(name)].filter((t) => t !== '')
  const half = Math.ceil(words.length / 2)
  return [words.slice(0, half).join(' '), words.slice(half).join(' ')].map(cut).filter((t) => t !== '')
}
