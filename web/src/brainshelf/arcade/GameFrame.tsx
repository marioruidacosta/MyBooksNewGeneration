import { useContext } from 'react'
import type { CSSProperties, ReactNode } from 'react'
import type { PuzzleView } from '../api/types'
import { KindIcon } from '../app/kinds'
import { KIND_STYLE } from '../app/kindStyle'
import type { Kind } from '../core/kinds'
import type { Lives } from '../core/pot'
import { BackLinkContext } from './backLink'

interface GameFrameProps {
  kind: Kind
  puzzle: PuzzleView
  lives: Lives | null
  /** Best score still reachable (see potFor). */
  pot: number
  /** Replaces the pot on the right of the top row (the quiz timer). */
  topRight?: ReactNode
  children?: ReactNode
}

/** The arcade frame every game shares: Back, lives and points pot on top, then the game's badge and the game. */
export function GameFrame({ kind, puzzle, lives, pot, topRight, children }: GameFrameProps) {
  const back = useContext(BackLinkContext)
  const style = KIND_STYLE[kind]
  const vars = { '--c': style.accent, '--g1': style.deep } as CSSProperties
  return (
    <div className="bs-frame" style={vars} data-kind={kind} data-status={puzzle.attempt.status}>
      <div className="bs-top">
        <span className="bs-top__back">{back}</span>
        {lives && (
          <span className="bs-lives">
            <span aria-hidden="true">
              {Array.from({ length: lives.total }, (_, i) => (
                <span key={i} className={i < lives.left ? 'bs-life' : 'bs-life bs-life--lost'}>{style.life}</span>
              ))}
            </span>
            <span className="visually-hidden">{lives.label}</span>
          </span>
        )}
        {topRight ?? (
          <span className="bs-pot">
            <span aria-hidden="true">{`⭐ ${pot}`}</span>
            <span className="visually-hidden">{`${pot} points possible`}</span>
          </span>
        )}
      </div>
      <h1 className="bs-badge">
        <span className="bs-badge__icon" aria-hidden="true"><KindIcon kind={kind} size={20} /></span>
        {style.title}
      </h1>
      {children}
    </div>
  )
}
