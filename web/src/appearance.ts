/**
 * The site's looks, as the app's (shared/.../data/Look.kt), in its order: Paper (warm ivory, following the system, the
 * default), Night and Midnight (the reading room after dark, in green and in ink blue), Sepia (a printed page), Ink
 * (black on white), Graphite (true black), Ocean and Dusk. All but Paper keep their light or dark whatever the system says.
 */
export type Theme = 'paper' | 'night' | 'midnight' | 'sepia' | 'ink' | 'graphite' | 'ocean' | 'dusk'

export const THEMES: { id: Theme; label: string }[] = [
  { id: 'paper', label: 'Paper' },
  { id: 'night', label: 'Night' },
  { id: 'midnight', label: 'Midnight' },
  { id: 'sepia', label: 'Sepia' },
  { id: 'ink', label: 'Ink' },
  { id: 'graphite', label: 'Graphite' },
  { id: 'ocean', label: 'Ocean' },
  { id: 'dusk', label: 'Dusk' },
]

/** Where this browser keeps the chosen look. */
export const THEME_KEY = 'mybooks.theme'

/** Looks that are Night in other colours: theme.css keeps every Night rule and swaps the colours by data-palette. */
const NIGHT_PALETTES: Partial<Record<Theme, true>> = { midnight: true }

/** The paper of each look that doesn't follow the system. index.html's first-paint script repeats these. */
const PAPERS: Partial<Record<Theme, string>> = {
  night: '#0f1c18',
  midnight: '#0e1522',
  sepia: '#f3e9d2',
  ink: '#ffffff',
  graphite: '#000000',
  ocean: '#eef6f8',
  dusk: '#f6f2fa',
}

/** The look chosen in this browser; Paper until one is chosen (and for a look no longer offered). */
export function loadTheme(): Theme {
  try {
    const stored = window.localStorage.getItem(THEME_KEY)
    return THEMES.find((t) => t.id === stored)?.id ?? 'paper'
  } catch {
    return 'paper'
  }
}

/**
 * The colour the browser paints its own bars with (the status bar of the installed app, the address bar): the page's
 * paper. Paper follows the system, so it is the dark paper too when the system is dark.
 */
export function themeColor(theme: Theme): string {
  const paper = PAPERS[theme]
  if (paper) return paper
  const dark = typeof window.matchMedia === 'function' && window.matchMedia('(prefers-color-scheme: dark)').matches
  return dark ? '#1a1a1a' : '#fbf9f4'
}

/** Shows [theme] on the page (theme.css reads data-theme and data-palette on the root element) and in the browser's bars. */
export function applyTheme(theme: Theme): void {
  const root = document.documentElement
  if (NIGHT_PALETTES[theme]) {
    root.dataset.theme = 'night'
    root.dataset.palette = theme
  } else {
    root.dataset.theme = theme
    delete root.dataset.palette
  }
  document.querySelector('meta[name="theme-color"]')?.setAttribute('content', themeColor(theme))
}

/** Shows [theme] and keeps it for this browser's next visits. */
export function chooseTheme(theme: Theme): void {
  applyTheme(theme)
  try {
    window.localStorage.setItem(THEME_KEY, theme)
  } catch {
    // Not kept this time; the page still changes.
  }
}
