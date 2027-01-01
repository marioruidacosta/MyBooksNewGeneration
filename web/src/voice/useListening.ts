import { useCallback, useEffect, useRef, useState } from 'react'
import { listen, savedLanguage, saveLanguage, type Language, type Listening } from './speech'

/** Listening as a screen needs it: on or off, in which language, and what went wrong. Leaving the screen stops it. */
export function useListening(onText: (text: string, final: boolean) => void, keepGoing = false) {
  const [on, setOn] = useState(false)
  const [problem, setProblem] = useState<string | null>(null)
  const [language, setLanguage] = useState(savedLanguage)
  const session = useRef<Listening | null>(null)
  const heard = useRef(onText)
  heard.current = onText

  const begin = useCallback((spoken: Language) => {
    session.current?.abandon()
    setProblem(null)
    setOn(true)
    session.current = listen(spoken, {
      keepGoing,
      onText: (text, final) => heard.current(text, final),
      onEnd: (wrong) => {
        session.current = null
        setOn(false)
        setProblem(wrong)
      },
    })
  }, [keepGoing])
  useEffect(() => () => session.current?.abandon(), [])

  return {
    on,
    problem,
    language,
    start: () => begin(savedLanguage()),
    stop: () => session.current?.stop(),
    /** Stops and forgets what was being said. */
    cancel: () => {
      session.current?.abandon()
      session.current = null
      setOn(false)
      setProblem(null)
    },
    /** Another language starts again at once: nothing said in it was understood. */
    speak: (next: Language) => {
      saveLanguage(next)
      setLanguage(next)
      if (session.current) begin(next)
    },
  }
}
