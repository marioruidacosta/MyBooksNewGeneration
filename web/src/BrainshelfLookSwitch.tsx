import { chooseBrainshelfLook } from './appearance'
import { useBrainshelfLook } from './useBrainshelfLook'

/**
 * The Brainshelf look: the arcade (always dark, the default) or the chosen theme's colours. On a phone it sits next to
 * Theme in More, with its words ([showLabel]); on a computer at the end of Brainshelf's tabs, where the select's own
 * choices say enough. The select is named either way.
 */
export function BrainshelfLookSwitch({ className = 'look-switch', showLabel = false }: { className?: string; showLabel?: boolean }) {
  const look = useBrainshelfLook()
  return (
    <label className={className}>
      <span className={showLabel ? undefined : 'visually-hidden'}>Brainshelf look</span>
      <select
        className="theme-switch"
        aria-label="Brainshelf look"
        value={look}
        onChange={(e) => chooseBrainshelfLook(e.target.value === 'theme' ? 'theme' : 'arcade')}
      >
        <option value="arcade">Arcade (always dark)</option>
        <option value="theme">Follow app theme</option>
      </select>
    </label>
  )
}
