import { useCallback, useEffect, useRef, useState } from 'react'
import { listen, savedLanguage, saveLanguage, type Language, type Listening } from './speech'

/** Listening as a screen needs it: on or off, in which language, and what went wrong. Leaving the screen stops it. */
export function useListening(onText: (text: string, final: boolean) => void) {
  const [on, setOn] = useState(false)
  const [problem, setProblem] = useState<string | null>(null)
  const [language, setLanguage] = useState(savedLanguage)
  const session = useRef<Listening | null>(null)
  /** Nobody ended it: after a pause it listens again. */
  const goesOn = useRef(false)
  const heard = useRef(onText)
  heard.current = onText

  const begin = useCallback((spoken: Language) => {
    session.current?.abandon()
    setProblem(null)
    setOn(true)
    goesOn.current = true
    session.current = listen(spoken, {
      onText: (text, final) => heard.current(text, final),
      onEnd: (wrong) => {
        session.current = null
        goesOn.current = false
        setOn(false)
        setProblem(wrong)
      },
    })
  }, [])
  useEffect(() => () => session.current?.abandon(), [])

  /** Stops at once, and forgets what was being said. */
  const leave = () => {
    session.current?.abandon()
    session.current = null
    setOn(false)
    setProblem(null)
  }

  return {
    on,
    problem,
    language,
    start: () => begin(savedLanguage()),
    stop: () => {
      goesOn.current = false
      session.current?.stop()
    },
    cancel: () => {
      goesOn.current = false
      leave()
    },
    /** As [cancel], until [resume]. */
    pause: leave,
    /** Listens again after [pause], unless it was ended; says whether it does. */
    resume: () => {
      if (goesOn.current) begin(savedLanguage())
      return goesOn.current
    },
    /** Another language starts again at once: nothing said in it was understood. */
    speak: (next: Language) => {
      saveLanguage(next)
      setLanguage(next)
      if (session.current) begin(next)
    },
  }
}
