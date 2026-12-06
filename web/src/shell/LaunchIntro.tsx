import { useEffect, useState } from 'react'
import { APP_NAME } from '../appName'
import { OWL_FACE_SVG, svgUrl } from '../brand/owl'
import { prefersReducedMotion } from '../ui/motion'

/** How long the owl, the name and the shelf line take before the intro fades, and the fade. */
const SHOW_MS = 1500
const BRIEF_MS = 500
const FADE_MS = 350

/**
 * Opening the app: the owl appears, the name rises in beside it, a shelf line draws under them, then it all fades into
 * the app. A tap or a key skips it; with reduced motion it all just shows briefly.
 */
export function LaunchIntro({ reducedMotion = prefersReducedMotion(), onGone }: {
  reducedMotion?: boolean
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
          <img className="launch-intro__owl" src={svgUrl(OWL_FACE_SVG)} alt="" />
          <span className="wordmark launch-intro__word">
            <span>{APP_NAME}</span>
          </span>
        </span>
        <span className="launch-intro__shelf" />
      </div>
    </div>
  )
}
