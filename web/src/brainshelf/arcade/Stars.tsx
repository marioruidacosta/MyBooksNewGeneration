import { starsFor } from '../core/pot'

/** Up to three gold stars for a score; one image to screen readers ("2 of 3 stars"). */
export function Stars({ score, motion }: { score: number; motion: boolean }) {
  const n = starsFor(score)
  return (
    <span className="bs-stars" role="img" aria-label={`${n} of 3 stars`}>
      {[0, 1, 2].map((i) => (
        <span
          key={i}
          aria-hidden="true"
          className={`bs-star${i < n ? ' bs-star--on' : ''}${motion && i < n ? ' bs-pop' : ''}`}
          style={motion ? { animationDelay: `${i * 0.25}s` } : undefined}
        >
          ★
        </span>
      ))}
    </span>
  )
}
