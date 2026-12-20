import type { CSSProperties } from 'react'
import { KIND_STYLE } from '../app/kindStyle'
import type { Kind } from '../core/kinds'
import { prefersReducedMotion } from '../../ui/motion'
import { Stars } from './Stars'

interface FinishScreenProps {
  kind: Kind
  score: number
  /** One line on how it went, e.g. "1 wrong try · no hint". */
  detail: string
  todayScore: number
  /** The bar's label: "Today", or "Practice" on a past day. */
  label?: string
  /** 100 per puzzle of the day. */
  dayMax: number
  /** The next unplayed game, if any. */
  next?: { kind: Kind; onPlay: () => void }
  onBoard: () => void
  reducedMotion?: boolean
}

const CONFETTI = ['#ffd23f', '#f15bb5', '#1fb59a', '#4f8cff', '#ff9f1c']

/** A finished game: stars, the points won, today's bar and one tap to the next game. */
export function FinishScreen({ kind, score, detail, todayScore, label = 'Today', dayMax, next, onBoard, reducedMotion = prefersReducedMotion() }: FinishScreenProps) {
  const motion = !reducedMotion
  const style = KIND_STYLE[kind]
  const share = dayMax > 0 ? Math.min(100, Math.round((100 * todayScore) / dayMax)) : 0
  return (
    <section className="bs-finish" style={{ '--c': style.accent } as CSSProperties} aria-live="polite">
      {motion && score > 0 && (
        <span aria-hidden="true">
          {CONFETTI.map((c, i) => (
            <span key={c} className="bs-confetti" style={{ left: `${10 + i * 19}%`, background: c, animationDelay: `${(i * 0.37) % 1.6}s` }} />
          ))}
        </span>
      )}
      <p className="bs-finish__title">{style.title}</p>
      <Stars score={score} motion={motion} />
      <p className="bs-finish__big">{`+${score}`}</p>
      {detail && <p className="bs-finish__detail">{detail}</p>}
      <div className="bs-panel bs-finish__today">
        <p className="bs-label">{label}</p>
        <div className="bs-bar" aria-hidden="true">
          <div className={motion ? 'bs-bar__fill bs-shine' : 'bs-bar__fill'} style={{ width: `${share}%` }} />
        </div>
        <p className="bs-finish__sum">{`${todayScore} / ${dayMax}`}</p>
      </div>
      {next && (
        <button type="button" className="bs-b3 bs-b3--gold" onClick={next.onPlay}>
          {`Next: ${KIND_STYLE[next.kind].title}`}
        </button>
      )}
      <button type="button" className="bs-b3 bs-b3--ghost" onClick={onBoard}>Back to board</button>
    </section>
  )
}
