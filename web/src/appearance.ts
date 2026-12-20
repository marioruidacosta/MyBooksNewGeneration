/**
 * The site's looks, as the app's (shared/.../data/Look.kt), in its order: Classic (Goodreads' app, the default: light,
 * dark, or as the system is), Paper (warm ivory, following the system), Night (the reading room after dark), Sepia (a
 * printed page), Ink (black on white) and Ocean. All but Classic and Paper keep their light or dark whatever the system says.
 */
export type Theme = 'classic' | 'classic-light' | 'classic-dark' | 'paper' | 'night' | 'sepia' | 'ink' | 'ocean'

export const THEMES: { id: Theme; label: string }[] = [
  { id: 'classic', label: 'Classic' },
  { id: 'classic-light', label: 'Classic light' },
  { id: 'classic-dark', label: 'Classic dark' },
  { id: 'paper', label: 'Paper' },
  { id: 'night', label: 'Night' },
  { id: 'sepia', label: 'Sepia' },
  { id: 'ink', label: 'Ink' },
  { id: 'ocean', label: 'Ocean' },
]

/** Classic's modes, as Goodreads offers them, in its order. */
export const CLASSIC_MODES: { id: Theme; label: string }[] = [
  { id: 'classic-light', label: 'Light' },
  { id: 'classic-dark', label: 'Dark' },
  { id: 'classic', label: 'Use system setting' },
]

/** Where this browser keeps the chosen look. */
export const THEME_KEY = 'mybooks.theme'

/** Looks no longer offered, and the nearest one each became (the app moves them the same way). index.html repeats these. */
const RETIRED: Record<string, Theme> = { midnight: 'night', graphite: 'classic-dark', dusk: 'paper' }

/** The colour of each look's bars that doesn't follow the system: Classic's warm grey, else the paper. index.html repeats these. */
const BARS: Partial<Record<Theme, string>> = {
  'classic-light': '#f3f1eb',
  'classic-dark': '#33362e',
  night: '#0f1c18',
  sepia: '#f3e9d2',
  ink: '#ffffff',
  ocean: '#eef6f8',
}

/** The look chosen in this browser; Classic until one is chosen (and for a look no longer offered), or the nearest. */
export function loadTheme(): Theme {
  try {
    const stored = window.localStorage.getItem(THEME_KEY) ?? ''
    return THEMES.find((t) => t.id === stored)?.id ?? RETIRED[stored] ?? 'classic'
  } catch {
    return 'classic'
  }
}

/**
 * The colour the browser paints its own bars with (the status bar of the installed app, the address bar): the look's
 * bars. Classic and Paper follow the system, so they take their dark one too when the system is dark.
 */
export function themeColor(theme: Theme): string {
  const bar = BARS[theme]
  if (bar) return bar
  const dark = typeof window.matchMedia === 'function' && window.matchMedia('(prefers-color-scheme: dark)').matches
  if (theme === 'classic') return dark ? '#33362e' : '#f3f1eb'
  return dark ? '#1a1a1a' : '#fbf9f4'
}

/** Shows [theme] on the page (theme.css reads data-theme on the root element) and in the browser's bars. */
export function applyTheme(theme: Theme): void {
  document.documentElement.dataset.theme = theme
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

/** How Brainshelf looks: the arcade (always dark, the default) or Libravio's chosen theme. */
export type BrainshelfLook = 'arcade' | 'theme'

/** Where this browser keeps the Brainshelf look. */
export const BRAINSHELF_LOOK_KEY = 'mybooks.brainshelfLook'

/** Sent on the window when the Brainshelf look is chosen in this tab (other tabs hear `storage`). */
export const BRAINSHELF_LOOK_EVENT = 'mybooks:brainshelf-look'

/** The Brainshelf look chosen in this browser; the arcade until one is chosen, or when it can't be read. */
export function loadBrainshelfLook(): BrainshelfLook {
  try {
    return window.localStorage.getItem(BRAINSHELF_LOOK_KEY) === 'theme' ? 'theme' : 'arcade'
  } catch {
    return 'arcade'
  }
}

/** Keeps [look] for this browser and tells the open page, which changes at once. */
export function chooseBrainshelfLook(look: BrainshelfLook): void {
  try {
    window.localStorage.setItem(BRAINSHELF_LOOK_KEY, look)
  } catch {
    // Not kept this time; the page still changes.
  }
  window.dispatchEvent(new Event(BRAINSHELF_LOOK_EVENT))
}
