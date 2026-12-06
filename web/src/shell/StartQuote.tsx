import { useCallback, useEffect, useState } from 'react'
import { cachedPortrait, missPortrait, portraitUrl, type PortraitFetch } from '../quotes/daily'
import type { BookQuote } from '../quotes/quotes'
import { pickStartQuote } from '../quotes/startQuote'
import { prefersReducedMotion } from '../ui/motion'
import { LaunchIntro } from './LaunchIntro'

/** How long the quote stays, and its fade (the intro's). */
const SHOW_MS = 1800
const FADE_MS = 350

type Props = {
  /** The quote to show; one at random (not the last start's) when left out. */
  quote?: BookQuote
  reducedMotion?: boolean
  /** Looks the portrait up for next time; the browser's `fetch` when left out. */
  fetchImpl?: PortraitFetch
  /** Behind the intro: shown, but its time starts when this turns false. */
  held?: boolean
  /** Told once, when the quote has gone. */
  onDone?: () => void
}

/**
 * A writer's quote after the intro: the text, "— Author" and the work, over the author's portrait when it is already
 * on this device. It stays 1.8 s and fades into the app; a tap or a key skips it. It never waits for the network: a
 * portrait not saved yet is looked up after it shows, for the next time that author comes up.
 */
export function StartQuote({ quote, reducedMotion = prefersReducedMotion(), fetchImpl, held = false, onDone }: Props) {
  const [q] = useState(() => quote ?? pickStartQuote())
  const [portrait, setPortrait] = useState(() => cachedPortrait(q.wiki))
  const [phase, setPhase] = useState<'showing' | 'leaving' | 'gone'>('showing')

  const leave = () => {
    if (!reducedMotion) return setPhase('leaving')
    setPhase('gone')
    onDone?.()
  }

  useEffect(() => {
    // Only the lookup: its answer is kept for next time, not shown now.
    if (cachedPortrait(q.wiki) === null) void portraitUrl(q.wiki, fetchImpl)
  }, [q.wiki, fetchImpl])

  useEffect(() => {
    if (held || phase === 'gone') return
    const t = setTimeout(() => {
      if (phase === 'leaving' || reducedMotion) {
        setPhase('gone')
        onDone?.()
      } else setPhase('leaving')
    }, phase === 'showing' ? SHOW_MS : FADE_MS)
    return () => clearTimeout(t)
  }, [held, phase, reducedMotion, onDone])

  useEffect(() => {
    if (held || phase !== 'showing') return
    const skip = () => {
      if (!reducedMotion) return setPhase('leaving')
      setPhase('gone')
      onDone?.()
    }
    window.addEventListener('keydown', skip)
    return () => window.removeEventListener('keydown', skip)
  }, [held, phase, reducedMotion, onDone])

  if (phase === 'gone') return null
  return (
    <div className={`start-quote${phase === 'leaving' ? ' start-quote--leaving' : ''}`} onClick={() => !held && phase === 'showing' && leave()}>
      <figure className="start-quote__inner">
        {portrait !== null && (
          <img
            className="start-quote__portrait"
            src={portrait}
            alt=""
            referrerPolicy="no-referrer"
            onError={() => {
              missPortrait(q.wiki)
              setPortrait(null)
            }}
          />
        )}
        <blockquote lang={q.lang}>{q.text}</blockquote>
        <figcaption>
          <span>{`— ${q.author}`}</span> <cite>{q.work}</cite>
        </figcaption>
      </figure>
    </div>
  )
}

/** Opening the app: the intro, then the quote, which waits under the intro so the intro's fade shows it. */
export function Opening({ reducedMotion, fetchImpl }: { reducedMotion?: boolean; fetchImpl?: PortraitFetch }) {
  const [introGone, setIntroGone] = useState(false)
  const [quoteGone, setQuoteGone] = useState(false)
  // Kept the same across renders: both are timer effects' dependencies, and a new one would restart the timer.
  const onQuoteDone = useCallback(() => setQuoteGone(true), [])
  const onIntroGone = useCallback(() => setIntroGone(true), [])
  return (
    <>
      {!quoteGone && <StartQuote reducedMotion={reducedMotion} fetchImpl={fetchImpl} held={!introGone} onDone={onQuoteDone} />}
      {!introGone && <LaunchIntro reducedMotion={reducedMotion} onGone={onIntroGone} />}
    </>
  )
}
