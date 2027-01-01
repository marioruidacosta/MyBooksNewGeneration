import { useEffect, useRef, useState, type ReactNode } from 'react'
import { canListen } from './speech'
import { useListening } from './useListening'
import { LanguageChoice, MicButton, Wave } from './VoiceParts'

/** [said] after what is there: a space between, and a capital to start a sentence. */
export function joined(before: string, said: string): string {
  const start = /(^|[.!?…]\s*|\n)$/.test(before)
  const words = start ? said.charAt(0).toUpperCase() + said.slice(1) : said
  return before === '' || /\s$/.test(before) ? before + words : `${before} ${words}`
}

type Props = {
  /** What the text is, for the microphone's name: "Speak your notes". */
  label: string
  value: string
  limit?: number
  /** The whole text, as it is being spoken. */
  onChange: (text: string) => void
  /** The speaking is over: what is there can be saved. */
  onDone?: () => void
  /** The text box. */
  children: ReactNode
}

/** A text box with a microphone: what is said is added at the end, as it is heard. Just the box where it can't listen. */
export function Dictation({ label, value, limit, onChange, onDone, children }: Props) {
  const [possible] = useState(canListen)
  /** What was there before the words now being said, and what was last put in the box. */
  const before = useRef('')
  const written = useRef<string | null>(null)
  const now = useRef(value)
  now.current = value
  const { on, problem, language, start, stop, speak } = useListening((said, final) => {
    // Typed in meanwhile: the words go after that.
    if (written.current !== now.current) before.current = now.current
    const text = joined(before.current, said).slice(0, limit)
    written.current = text
    now.current = text
    onChange(text)
    if (final) before.current = text
  }, true)

  const done = useRef(onDone)
  done.current = onDone
  const was = useRef(false)
  useEffect(() => {
    if (was.current && !on) done.current?.()
    was.current = on
  }, [on])
  // Left while still speaking: what is there is saved all the same.
  useEffect(() => () => {
    if (was.current) done.current?.()
  }, [])

  if (!possible) return children
  return (
    <div className={on ? 'voice-note is-on' : 'voice-note'}>
      <div className="voice-note__box">
        {children}
        <MicButton
          on={on} label={label}
          onClick={() => {
            if (on) return stop()
            before.current = value
            written.current = value
            start()
          }}
        />
      </div>
      {on && (
        <div className="voice-strip">
          <Wave />
          <span role="status">Listening…</span>
          <LanguageChoice language={language} onChange={speak} />
          <button type="button" onClick={stop}>Stop</button>
        </div>
      )}
      {problem && <small role="alert">{problem}</small>}
    </div>
  )
}
