import { chooseBrainshelfLook } from './appearance'
import { useBrainshelfLook } from './useBrainshelfLook'

/**
 * The Brainshelf look, next to the theme: the arcade (always dark, the default) or the chosen theme's colours. The top
 * bar has no room for the words, so they show only where asked ([showLabel]); the select is named either way.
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
