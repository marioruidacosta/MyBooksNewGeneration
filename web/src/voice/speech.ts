// The browser's own speech to text (Chrome, Edge, Safari; not Firefox). The browser may send the sound to its maker;
// Libravio only gets the words.

export type Language = 'en' | 'pt'
export const LANGUAGES: { language: Language; name: string }[] = [
  { language: 'en', name: 'English' },
  { language: 'pt', name: 'Português' },
]

type Phrase = ArrayLike<{ transcript: string }> & { isFinal?: boolean }
type Recognition = {
  lang: string
  interimResults: boolean
  continuous: boolean
  onaudiostart: (() => void) | null
  onresult: ((e: { results: ArrayLike<Phrase> }) => void) | null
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

/** What went wrong, for the person. */
function problemOf(error: string): string {
  switch (error) {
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

/** Without any words for this long, the microphone is turned off: a note leaves time to think. */
const QUIET_MS = { note: 30_000, phrase: 10_000 }
/** Between a stretch without words and the next, so that a browser that ends at once isn't asked again and again. */
const RESTART_MS = 250

/** One recogniser can hear phrase after phrase, with no gap between them. Chrome on Android repeats the words then. */
const hearsOn = () => !/Android/i.test(navigator.userAgent)

const wordsIn = (phrases: Phrase[]) => phrases.map((p) => p[0].transcript).join(' ').replace(/\s+/g, ' ').trim()

type Options = {
  /** Goes on after a pause, until stopped or long without words; otherwise it ends with the first phrase. */
  keepGoing: boolean
  /** The words of the phrase so far, then once more when they are [final]. */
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
  /** Heard, not final yet. */
  let words = ''
  let lastWords: ReturnType<typeof setTimeout> | undefined
  let restart: ReturnType<typeof setTimeout> | undefined
  let quiet: ReturnType<typeof setTimeout> | undefined

  const close = () => {
    over = true
    for (const timer of [lastWords, restart, quiet]) clearTimeout(timer)
  }
  const finish = (problem: string | null) => {
    if (over) return
    close()
    onEnd(problem)
  }
  /** What was shown stays, also when the browser takes it back at the end of a phrase. */
  const settle = () => {
    if (words === '') return false
    const said = words
    words = ''
    onText(said, true)
    return true
  }
  const waitForWords = () => {
    clearTimeout(quiet)
    quiet = setTimeout(() => {
      const said = settle()
      current?.abort()
      finish(keepGoing ? 'Nothing was heard for a while, so the microphone is off.' : said ? null : problemOf('no-speech'))
    }, keepGoing ? QUIET_MS.note : QUIET_MS.phrase)
  }
  const begin = () => {
    restart = undefined
    if (!Recogniser) return finish("This browser can't listen.")
    const r = new Recogniser()
    current = r
    /** How many of its phrases were handed over. */
    let settled = 0
    let error: string | null = null
    r.lang = localeOf(language)
    r.interimResults = true
    r.continuous = keepGoing && hearsOn()
    // Only now: the person may first have to allow the microphone.
    r.onaudiostart = () => {
      if (!over && quiet === undefined) waitForWords()
    }
    r.onresult = (e) => {
      if (over) return
      const phrases = Array.from(e.results)
      while (r.continuous && phrases[settled]?.isFinal) {
        const phrase = wordsIn([phrases[settled]])
        settled += 1
        if (phrase !== '') words = phrase
        // Taken back, with nothing after it yet.
        else if (settled < phrases.length) continue
        if (settle()) waitForWords()
      }
      const heard = wordsIn(phrases.slice(settled))
      if (heard === '') return
      words = heard
      waitForWords()
      onText(words, false)
    }
    r.onerror = (e) => {
      error = e.error
    }
    // A browser ends a stretch whenever it likes, often with no words though there was speech: that alone isn't the end.
    r.onend = () => {
      if (over) return
      const said = settle()
      if (stopping || (said && !keepGoing)) return finish(null)
      if (error !== null && error !== 'no-speech') return finish(problemOf(error))
      if (said) return begin()
      if (quiet === undefined) waitForWords()
      restart = setTimeout(begin, RESTART_MS)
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
      if (restart !== undefined) return finish(null)
      current?.stop()
      if (!over) lastWords = setTimeout(() => current?.onend?.(), LAST_WORDS_MS)
    },
    abandon: () => {
      close()
      current?.abort()
    },
  }
}
