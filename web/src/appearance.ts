/**
 * The site's looks, as the app's (shared/.../data/Look.kt), in its order: Libravio (what someone new sees, light or dark as
 * the system is), Reading Room (dark), Azulejo, Card Catalogue, Paperback and Ink (light), then Classic (Goodreads' app:
 * light, dark, or as the system is). looks.css draws the first six, theme.css Classic.
 */
export type Theme =
  | 'libravio' | 'reading-room' | 'azulejo' | 'catalogue' | 'paperback' | 'ink'
  | 'classic' | 'classic-light' | 'classic-dark'

export const THEMES: { id: Theme; label: string }[] = [
  { id: 'libravio', label: 'Libravio' },
  { id: 'reading-room', label: 'Reading Room' },
  { id: 'azulejo', label: 'Azulejo' },
  { id: 'catalogue', label: 'Card Catalogue' },
  { id: 'paperback', label: 'Paperback' },
  { id: 'ink', label: 'Ink' },
  { id: 'classic', label: 'Classic' },
  { id: 'classic-light', label: 'Classic light' },
  { id: 'classic-dark', label: 'Classic dark' },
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
const RETIRED: Record<string, Theme> = {
  paper: 'libravio', dusk: 'libravio', night: 'reading-room', midnight: 'reading-room', sepia: 'catalogue', ocean: 'azulejo',
  graphite: 'classic-dark',
}

/** The colour of each look's top bar, for the looks that don't follow the system. index.html repeats these. */
const BARS: Partial<Record<Theme, string>> = {
  'reading-room': '#4a2b1b',
  azulejo: '#1b49a8',
  catalogue: '#4a3a2c',
  paperback: '#ffffff',
  ink: '#ffffff',
  'classic-light': '#f3f1eb',
  'classic-dark': '#33362e',
}

/** The top bar of the looks that follow the system: [light, dark]. index.html repeats these. */
const FOLLOWS: Partial<Record<Theme, [string, string]>> = {
  libravio: ['#1f5d5b', '#18494a'],
  classic: ['#f3f1eb', '#33362e'],
}

/** What this app keeps in the browser starts with one of these; other sites share the address. index.html repeats them. */
const OWN_KEYS = /^(mybooks\.|libravio\.|sb-)/

/**
 * The look chosen in this browser, or the nearest to one no longer offered. Nobody chose yet: Classic for someone who was
 * here before (it is what they had), Libravio for someone new. That is kept at once, so what the app stores next doesn't
 * change the answer.
 */
export function loadTheme(): Theme {
  try {
    const stored = window.localStorage.getItem(THEME_KEY)
    if (stored !== null) return THEMES.find((t) => t.id === stored)?.id ?? RETIRED[stored] ?? 'classic'
    const first: Theme = Object.keys(window.localStorage).some((key) => OWN_KEYS.test(key)) ? 'classic' : 'libravio'
    window.localStorage.setItem(THEME_KEY, first)
    return first
  } catch {
    return 'libravio'
  }
}

/** The colour the browser paints its own bars with (the status bar of the installed app, the address bar): the look's top bar. */
export function themeColor(theme: Theme): string {
  const bar = BARS[theme]
  if (bar) return bar
  const dark = typeof window.matchMedia === 'function' && window.matchMedia('(prefers-color-scheme: dark)').matches
  return (FOLLOWS[theme] ?? ['#ffffff', '#000000'])[dark ? 1 : 0]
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
