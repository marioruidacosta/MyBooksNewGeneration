import { memo, useEffect, useMemo, useRef, useState } from 'react'
import { CoverImage } from '../covers/CoverImage'
import { prefersReducedMotion } from '../ui/motion'
import { findSlice, network, sunburst, type Dot, type Network, type Placed, type Slice, type SunburstBy } from './libraryMap'
import { countBooks } from './mapCanvas'
import type { MapSpot } from './mapSpot'
import { NetworkStage } from './networkStage'
import { SunburstStage } from './sunburstStage'

type Row = { key: string; title: string; sub: string; placed?: Placed; onPick: () => void }

const bookRow = (p: Placed, onOpenBook: (id: string) => void): Row => ({
  key: p.book.id,
  title: p.book.title,
  sub: [p.book.authors, p.place.label].filter((t) => t !== '').join(' · '),
  placed: p,
  onPick: () => onOpenBook(p.book.id),
})

/** What is selected, in words: everything the drawing does can be done from here too. */
function MapList({ title, sub, back, rows }: { title: string; sub: string; back?: { label: string; run: () => void }; rows: Row[] }) {
  const list = useRef<HTMLElement>(null)
  const pick = (r: Row) => {
    // A circle or slice picked far down the list: its drawing and heading are above.
    if (!r.placed && list.current && list.current.getBoundingClientRect().top < 0) {
      list.current.parentElement?.querySelector('.map-stage')?.scrollIntoView?.({ block: 'start' })
    }
    r.onPick()
  }
  return (
    <section ref={list} className="map-list">
      <div className="map-list__head">
        <div aria-live="polite">
          <h2>{title}</h2>
          <p>{sub}</p>
        </div>
        {back && <button type="button" className="quiet" aria-label={back.label} onClick={back.run}>Back</button>}
      </div>
      <ul>
        {rows.map((r) => (
          <li key={r.key}>
            <button type="button" onClick={() => pick(r)}>
              {r.placed && <span className="map-list__cover" aria-hidden="true"><CoverImage book={r.placed.book} compact /></span>}
              <span className="map-list__text"><strong>{r.title}</strong><small>{r.sub}</small></span>
            </button>
          </li>
        ))}
      </ul>
    </section>
  )
}

/** The covers on the network. They stay as they are while it moves: only their places change. */
const Covers = memo(function Covers({ net, covers }: { net: Network; covers: Map<string, HTMLElement> }) {
  return net.nodes.map((n) => n.placed && (
    <span
      key={n.key}
      ref={(el) => {
        if (el) covers.set(n.key, el)
        else covers.delete(n.key)
      }}
    >
      <CoverImage book={n.placed.book} compact />
    </span>
  ))
})

/** Books linked by their tags and first author. */
export function NetworkView({ placed, spot, onOpenBook }: { placed: Placed[]; spot: MapSpot; onOpenBook: (id: string) => void }) {
  const mine = spot.network
  const [alone, setAlone] = useState(mine.alone)
  const [selected, setSelected] = useState(mine.selected)
  // The same books again (a sync, a rating) keep the drawing as it is.
  const of = JSON.stringify([alone, placed.map((p) => [p.book.id, p.book.title, p.book.authors, p.book.tags, p.book.coverUrl, p.place.location])])
  // eslint-disable-next-line react-hooks/exhaustive-deps
  const net = useMemo(() => (mine.drawn?.of === of ? mine.drawn.net : network(placed, alone)), [of])
  const dot = net.nodes.find((n) => n.key === selected) ?? null

  const box = useRef<HTMLDivElement>(null)
  const under = useRef<HTMLCanvasElement>(null)
  const labels = useRef<HTMLCanvasElement>(null)
  const tip = useRef<HTMLDivElement>(null)
  const layer = useRef<HTMLDivElement>(null)
  const [covers] = useState(() => new Map<string, HTMLElement>())
  const stage = useRef<NetworkStage | null>(null)

  useEffect(() => {
    if (!box.current || !under.current || !labels.current || !tip.current || !layer.current) return
    const parts = { box: box.current, under: under.current, labels: labels.current, tip: tip.current, layer: layer.current, covers }
    const s = new NetworkStage(net, parts, mine.drawn?.net === net ? mine.camera : null, prefersReducedMotion(), (d) => setSelected(d?.key ?? null))
    stage.current = s
    return () => {
      mine.drawn = { of, net }
      mine.camera = s.camera
      s.stop()
      stage.current = null
    }
  }, [net, of, covers, mine])
  useEffect(() => {
    mine.alone = alone
    mine.selected = selected
    stage.current?.select(dot)
  }, [mine, alone, selected, dot])

  return (
    <>
      <div className="map-frame">
        <div ref={box} className="map-stage map-stage--network" role="img" aria-label="Books linked by author and tag. The list below says the same.">
          <canvas ref={under} />
          <div ref={layer} className="map-stage__books" aria-hidden="true"><Covers net={net} covers={covers} /></div>
          <canvas ref={labels} className="map-stage__labels" />
          <div ref={tip} className="map-stage__tip" hidden />
        </div>
        <div className="map-zoom" role="group" aria-label="Zoom">
          <button type="button" aria-label="Zoom in" onClick={() => stage.current?.zoomIn(1.4)}>+</button>
          <button type="button" aria-label="Zoom out" onClick={() => stage.current?.zoomIn(1 / 1.4)}>−</button>
          <button type="button" aria-label="Show everything" onClick={() => stage.current?.showAll()}>⤢</button>
        </div>
      </div>
      <div className="map-key">
        <span><i style={{ background: 'var(--map-tag)' }} />Tag</span>
        <span><i style={{ background: 'var(--map-author)' }} />Author with 2 or more books</span>
        {net.alone > 0 && (
          <label>
            <input type="checkbox" checked={alone} onChange={(e) => setAlone(e.target.checked)} />
            {net.alone === 1 ? 'Show the book on its own' : `Show the ${String(net.alone)} books on their own`}
          </label>
        )}
      </div>
      <NetworkList net={net} dot={dot} total={placed.length} alone={alone} onSelect={setSelected} onOpenBook={onOpenBook} />
    </>
  )
}

function NetworkList({ net, dot, total, alone, onSelect, onOpenBook }: {
  net: Network
  dot: Dot | null
  total: number
  alone: boolean
  onSelect: (key: string | null) => void
  onOpenBook: (id: string) => void
}) {
  const kind = (d: Dot) => (d.kind === 'tag' ? 'Tag' : 'Author')
  if (!dot) {
    const hidden = net.alone > 0 && !alone ? ` (hidden)` : ''
    return (
      <MapList
        title="What goes together"
        sub={`${countBooks(total)}: ${String(total - net.alone)} linked by an author or a tag${net.alone > 0 ? `, ${String(net.alone)} on their own${hidden}` : ''}.`}
        rows={net.nodes.filter((n) => n.kind !== 'book').map((n) => ({
          key: n.key, title: n.name, sub: `${kind(n)} · ${countBooks(n.near.length)}`, onPick: () => onSelect(n.key),
        }))}
      />
    )
  }
  const back = { label: 'Back to everything', run: () => onSelect(null) }
  const books = (dots: Dot[]) => dots.flatMap((d) => (d.placed ? [bookRow(d.placed, onOpenBook)] : []))
  if (dot.kind !== 'book') {
    return <MapList title={dot.name} sub={`${kind(dot)} · ${countBooks(dot.near.length)}`} back={back} rows={books(dot.near)} />
  }
  const linked = [...new Set(dot.near.flatMap((h) => h.near))].filter((d) => d !== dot)
  return (
    <MapList
      title={dot.name}
      sub={linked.length > 0
        ? `Linked to ${linked.length === 1 ? '1 other book' : `${String(linked.length)} other books`} by ${dot.near.map((h) => h.name).join(', ')}`
        : 'No other book shares its author or tags'}
      back={back}
      rows={books([dot, ...linked])}
    />
  )
}

const BY: { id: SunburstBy; label: string }[] = [{ id: 'place', label: 'By place' }, { id: 'tag', label: 'By tag' }]

/** The library as rings: bookcase, column, shelf and books, or tag, author and books. */
export function SunburstView({ placed, spot, onOpenBook }: { placed: Placed[]; spot: MapSpot; onOpenBook: (id: string) => void }) {
  const mine = spot.sunburst
  const [by, setBy] = useState(mine.by)
  const [open, setOpen] = useState<{ at: string | null; selected: string | null }>({ at: mine.at, selected: mine.selected })
  const of = JSON.stringify(placed.map((p) => [p.book.id, p.book.title, p.book.authors, p.book.tags, p.place.location]))
  // eslint-disable-next-line react-hooks/exhaustive-deps
  const root = useMemo(() => sunburst(placed, by), [of, by])
  const found = findSlice(root, open.at)
  const at = found && !found.placed ? found : root
  const chosen = findSlice(at, open.selected)
  const selected = chosen?.placed ? chosen : null

  const box = useRef<HTMLDivElement>(null)
  const canvas = useRef<HTMLCanvasElement>(null)
  const tip = useRef<HTMLDivElement>(null)
  const stage = useRef<SunburstStage | null>(null)
  const now = useRef({ at, selected })

  const pick = (s: Slice) => {
    if (s.placed) setOpen({ at: s.up?.key ?? null, selected: s.key })
    else if (s.key !== now.current.at.key) setOpen({ at: s.key, selected: null })
    // The middle: first lets go of the chosen book, then goes back one ring.
    else if (now.current.selected) setOpen({ at: s.key, selected: null })
    else if (s.up) setOpen({ at: s.up.key, selected: null })
  }
  const tapped = useRef(pick)
  useEffect(() => {
    tapped.current = pick
    now.current = { at, selected }
    mine.by = by
    mine.at = at.key
    mine.selected = selected?.key ?? null
    stage.current?.show(at, selected)
  })
  useEffect(() => {
    if (!box.current || !canvas.current || !tip.current) return
    const parts = { box: box.current, canvas: canvas.current, tip: tip.current }
    const s = new SunburstStage(now.current.at, now.current.selected, by, parts, prefersReducedMotion(), (slice) => tapped.current(slice))
    stage.current = s
    return () => {
      s.stop()
      stage.current = null
    }
  }, [root, by])

  const path: string[] = []
  for (let s = at.up; s; s = s.up) path.unshift(s.say)
  const manyTags = by === 'tag' && at === root && placed.some((p) => p.book.tags.length > 1)
  const sub = [countBooks(at.count), path.join(' › '), manyTags ? 'a book with several tags counts under its first' : ''].filter((t) => t !== '').join(' · ')
  return (
    <>
      <div className="view-switch map-by" role="group" aria-label="Divide by">
        {BY.map((c) => (
          <button
            key={c.id}
            type="button"
            aria-pressed={by === c.id}
            onClick={() => {
              setBy(c.id)
              setOpen({ at: null, selected: null })
            }}
          >
            {c.label}
          </button>
        ))}
      </div>
      <div ref={box} className="map-stage" role="img" aria-label="The library as rings. The list below says the same.">
        <canvas ref={canvas} />
        <div ref={tip} className="map-stage__tip" hidden />
      </div>
      <MapList
        title={selected ? selected.name : at.say}
        sub={selected ? [selected.placed?.book.authors, selected.placed?.place.location].filter(Boolean).join(' · ') : sub}
        back={at.up ? { label: `Back to ${at.up.say}`, run: () => setOpen({ at: at.up?.key ?? null, selected: null }) } : undefined}
        rows={[...(selected ? [selected] : []), ...at.kids.filter((k) => k !== selected)].map((k) => (k.placed
          ? bookRow(k.placed, onOpenBook)
          : { key: k.key, title: k.say, sub: countBooks(k.count), onPick: () => pick(k) }))}
      />
    </>
  )
}
