import { useId } from 'react'

interface PowerUpProps {
  /** The button's name, e.g. "Hint" or "50:50". */
  label: string
  /** Shown on the button, e.g. "−30%". */
  cost?: string
  /** What using it costs, for screen readers, e.g. "Takes 30% off this game's points." */
  description?: string
  onClick: () => void
  disabled?: boolean
}

/** The yellow power-up button (the hint). */
export function PowerUp({ label, cost, description, onClick, disabled }: PowerUpProps) {
  const id = useId()
  return (
    <>
      <button type="button" className="bs-power" onClick={onClick} disabled={disabled} aria-describedby={description ? id : undefined}>
        <span aria-hidden="true">💡</span>
        {label}
        {cost && <span className="bs-power__cost" aria-hidden="true">{cost}</span>}
      </button>
      {description && <span id={id} className="visually-hidden">{description}</span>}
    </>
  )
}
