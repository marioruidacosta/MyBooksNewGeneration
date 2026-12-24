import { useEffect, useState } from 'react'
import { APP_NAME } from '../appName'
import { currentOccasion, GREETING, type Occasion } from '../brand/occasion'
import { OwlPicture } from '../brand/OwlPicture'
import { prefersReducedMotion } from '../ui/motion'

/** How long the owl, the name and the shelf line take before the intro fades, and the fade. */
const SHOW_MS = 2500
const BRIEF_MS = 500
const FADE_MS = 350

/**
 * Opening the app: the owl (dressed for the day) appears, looks around and blinks while the name rises in beside it, a
 * shelf line draws under them with the day's greeting, then it all fades into the app. A tap or a key skips it; with
 * reduced motion it all just shows briefly.
 */
export function LaunchIntro({ reducedMotion = prefersReducedMotion(), occasion = currentOccasion(), onGone }: {
  reducedMotion?: boolean
  occasion?: Occasion
  /** Told once, when the intro has faded away. */
  onGone?: () => void
}) {
  const [phase, setPhase] = useState<'showing' | 'leaving' | 'gone'>('showing')

  useEffect(() => {
    if (phase === 'gone') return
    const t = setTimeout(() => {
      if (phase === 'showing') return setPhase('leaving')
      setPhase('gone')
      onGone?.()
    }, phase === 'showing' ? (reducedMotion ? BRIEF_MS : SHOW_MS) : FADE_MS)
    return () => clearTimeout(t)
  }, [phase, reducedMotion, onGone])

  useEffect(() => {
    if (phase !== 'showing') return
    const skip = () => setPhase('leaving')
    window.addEventListener('keydown', skip)
    return () => window.removeEventListener('keydown', skip)
  }, [phase])

  if (phase === 'gone') return null
  return (
    <div
      className={`launch-intro${phase === 'leaving' ? ' launch-intro--leaving' : ''}`}
      aria-hidden="true"
      onClick={() => setPhase('leaving')}
    >
      <div className="launch-intro__inner">
        <span className="launch-intro__row">
          <OwlPicture kind="face" occasion={occasion} className="launch-intro__owl" move="turn" reducedMotion={reducedMotion} />
          <span className="wordmark launch-intro__word">
            <span>{APP_NAME}</span>
          </span>
        </span>
        <span className="launch-intro__shelf" />
        <span className="launch-intro__greeting">{GREETING[occasion]}</span>
      </div>
    </div>
  )
}
