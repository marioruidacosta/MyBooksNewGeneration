import { useState } from 'react'
import { chooseTheme, CLASSIC_MODES, loadTheme, THEMES, type Theme } from './appearance'

/** The look: Libravio and the five others, then Classic in Goodreads' three modes (light, dark, or as the system is); the choice stays in this browser. */
export function ThemeSwitch() {
  const [theme, setTheme] = useState<Theme>(loadTheme)
  return (
    <select
      className="theme-switch"
      aria-label="Theme"
      value={theme}
      onChange={(e) => {
        const next = THEMES.find((t) => t.id === e.target.value)?.id ?? 'libravio'
        setTheme(next)
        chooseTheme(next)
      }}
    >
      {THEMES.filter((t) => !t.id.startsWith('classic')).map((t) => (
        <option key={t.id} value={t.id}>
          {t.label}
        </option>
      ))}
      <optgroup label="Classic">
        {CLASSIC_MODES.map((t) => (
          <option key={t.id} value={t.id}>
            {t.label}
          </option>
        ))}
      </optgroup>
    </select>
  )
}
