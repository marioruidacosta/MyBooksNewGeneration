// The browser's own speech to text (Chrome, Edge, Safari; not Firefox). The browser may send the sound to its maker;
// Libravio only gets the words.

export type Language = 'en' | 'pt'
export const LANGUAGES: { language: Language; name: string }[] = [
  { language: 'en', name: 'English' },
  { language: 'pt', name: 'Português' },
]

type Recognition = {
  lang: string
  interimResults: boolean
  onresult: ((e: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void) | null
  onerror: ((e: { error: string }) => void) | null
  onend: (() => void) | null
  start: () => void
  stop: () => void
  abort: () => void
}
type WithSpeech = { SpeechRecognition?: new () => Recognition; webkitSpeechRecognition?: new () => Recognition }

const recognition = () => {
  const w = globalThis as WithSpeech
  return w.SpeechRecognition ?? w.webkitSpeechRecognition
}

/** Whether this browser can listen; without it there is no microphone to press. */
export const canListen = (): boolean => recognition() !== undefined

const KEY = 'voice-language'
const browserIsPortuguese = () => typeof navigator !== 'undefined' && navigator.language.toLowerCase().startsWith('pt')

/** The language last chosen on this device, else the browser's. */
export function savedLanguage(): Language {
  try {
    const saved = localStorage.getItem(KEY)
    if (saved === 'en' || saved === 'pt') return saved
  } catch {
    // Private browsing: the browser's language.
  }
  return browserIsPortuguese() ? 'pt' : 'en'
}
export function saveLanguage(language: Language): void {
  try {
    localStorage.setItem(KEY, language)
  } catch {
    // Not kept: asked again next time.
  }
}

const localeOf = (language: Language): string => {
  if (language === 'pt') return 'pt-PT'
  return typeof navigator !== 'undefined' && navigator.language.startsWith('en-') ? navigator.language : 'en-GB'
}

/** What went wrong, for the person; null when nothing needs saying. */
function problemOf(error: string): string | null {
  switch (error) {
    case 'aborted': return null
    case 'no-speech': return 'Nothing was heard. Try again.'
    case 'not-allowed':
    case 'service-not-allowed': return "The microphone isn't allowed. Allow it in the browser's settings for this site, then try again."
    case 'audio-capture': return 'No microphone was found.'
    case 'network': return 'Speaking needs an internet connection. Check it and try again.'
    case 'language-not-supported': return "This browser can't listen in that language."
    default: return "Couldn't listen. Try again."
  }
}

/** How long a browser may take to hand over the last words after Stop. */
const LAST_WORDS_MS = 2_000

type Options = {
  /** Goes on after a pause, until stopped or nothing more is said. */
  keepGoing: boolean
  /** The words so far, then once more when they are [final]. */
  onText: (text: string, final: boolean) => void
  onEnd: (problem: string | null) => void
}

export type Listening = { stop: () => void; abandon: () => void }

/** Starts listening. [Listening.stop] keeps what was said; [Listening.abandon] says nothing more. */
export function listen(language: Language, { keepGoing, onText, onEnd }: Options): Listening {
  const Recogniser = recognition()
  let over = false
  let stopping = false
  let current: Recognition | null = null
  let timer: ReturnType<typeof setTimeout> | undefined

  const finish = (problem: string | null) => {
    if (over) return
    over = true
    clearTimeout(timer)
    onEnd(problem)
  }
  const begin = () => {
    if (!Recogniser) return finish("This browser can't listen.")
    const r = new Recogniser()
    current = r
    let words = ''
    let error: string | null = null
    r.lang = localeOf(language)
    r.interimResults = true
    r.onresult = (e) => {
      if (over) return
      words = Array.from(e.results, (result) => result[0].transcript).join(' ').replace(/\s+/g, ' ').trim()
      if (words !== '') onText(words, false)
    }
    r.onerror = (e) => {
      error = e.error
    }
    // Each stretch of speech ends by itself: the words are final only now (not every browser marks them so).
    r.onend = () => {
      if (over) return
      if (words !== '') {
        onText(words, true)
        if (keepGoing && !stopping && (error === null || error === 'no-speech')) return begin()
        return finish(null)
      }
      if (stopping || (keepGoing && error === 'no-speech')) return finish(null)
      finish(problemOf(error ?? 'no-speech'))
    }
    try {
      r.start()
    } catch {
      finish(problemOf(''))
    }
  }
  begin()
  return {
    stop: () => {
      stopping = true
      current?.stop()
      if (!over) timer = setTimeout(() => current?.onend?.(), LAST_WORDS_MS)
    },
    abandon: () => {
      over = true
      clearTimeout(timer)
      current?.abort()
    },
  }
}
