import { useEffect, useState, type CSSProperties, type MouseEvent } from 'react'
import { nearestWord, passage, type PageWord } from './pageText'

type Props = {
  photo: Blob
  /** The words read off the photo, in reading order, with their boxes in the photo's pixels. */
  words: PageWord[]
  /** The photo's size in pixels, which the word boxes are measured in. */
  size: { width: number; height: number }
  onUse: (text: string) => void
  onRetake: () => void
}

/**
 * A photo of a page with its words: tap the first and last words of the quote and the passage between them lights up
 * (a third tap starts again). Use this sends the passage, Whole page all the text. The photo is only shown here.
 */
export function PhotoQuote({ photo, words, size, onUse, onRetake }: Props) {
  const [url, setUrl] = useState<string | null>(null)
  const [first, setFirst] = useState<number | null>(null)
  const [last, setLast] = useState<number | null>(null)

  useEffect(() => {
    const u = URL.createObjectURL(photo)
    setUrl(u)
    return () => URL.revokeObjectURL(u)
  }, [photo])

  const tap = (i: number) => {
    if (first === null || last !== null) {
      setFirst(i)
      setLast(null)
    } else {
      setLast(i)
    }
  }
  const from = first === null ? -1 : Math.min(first, last ?? first)
  const to = first === null ? -1 : Math.max(first, last ?? first)
  const pct = (v: number, of: number) => `${(v / of) * 100}%`
  // A tap between words (on a phone the words are small) marks the nearest one.
  const tapPage = (e: MouseEvent<HTMLDivElement>) => {
    const r = e.currentTarget.getBoundingClientRect()
    if (r.width === 0 || r.height === 0) return
    const i = nearestWord(words, ((e.clientX - r.left) / r.width) * size.width, ((e.clientY - r.top) / r.height) * size.height)
    if (i >= 0) tap(i)
  }

  return (
    <div className="photo-quote">
      <p className="hint">Tap the first and last words of the quote.</p>
      <div className="photo-quote__page" style={{ '--photo-ratio': String(size.width / size.height) } as CSSProperties} onClick={tapPage}>
        {url && <img src={url} alt="The photo of the page" />}
        {words.map((w, i) => (
          <button
            key={i}
            type="button"
            className="photo-word"
            aria-label={w.text}
            aria-pressed={i >= from && i <= to}
            style={{
              left: pct(w.box.x0, size.width),
              top: pct(w.box.y0, size.height),
              width: pct(w.box.x1 - w.box.x0, size.width),
              height: pct(w.box.y1 - w.box.y0, size.height),
            }}
            onClick={(e) => {
              e.stopPropagation()
              tap(i)
            }}
          />
        ))}
      </div>
      <div className="photo-quote__actions">
        <button type="button" className="primary" disabled={first === null} onClick={() => first !== null && onUse(passage(words, first, last ?? first))}>
          Use this
        </button>
        <button type="button" onClick={() => onUse(passage(words, 0, words.length - 1))}>
          Whole page
        </button>
        <button type="button" className="quiet" onClick={onRetake}>
          Retake
        </button>
      </div>
    </div>
  )
}
