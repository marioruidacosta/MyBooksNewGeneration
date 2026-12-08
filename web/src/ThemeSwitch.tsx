import { useState } from 'react'
import { chooseTheme, CLASSIC_MODES, loadTheme, THEMES, type Theme } from './appearance'

/**
 * The look, from the top bar: Classic in Goodreads' three modes (light, dark, or as the system is), then Paper, Night,
 * Sepia, Ink and Ocean; the choice stays in this browser.
 */
export function ThemeSwitch() {
  const [theme, setTheme] = useState<Theme>(loadTheme)
  return (
    <select
      className="theme-switch"
      aria-label="Theme"
      value={theme}
      onChange={(e) => {
        const next = THEMES.find((t) => t.id === e.target.value)?.id ?? 'classic'
        setTheme(next)
        chooseTheme(next)
      }}
    >
      <optgroup label="Classic">
        {CLASSIC_MODES.map((t) => (
          <option key={t.id} value={t.id}>
            {t.label}
          </option>
        ))}
      </optgroup>
      {THEMES.filter((t) => !t.id.startsWith('classic')).map((t) => (
        <option key={t.id} value={t.id}>
          {t.label}
        </option>
      ))}
    </select>
  )
}
