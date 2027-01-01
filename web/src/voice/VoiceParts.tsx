import { useId } from 'react'
import { LANGUAGES, type Language } from './speech'

/** The microphone: starts listening, or stops it. */
export function MicButton({ on, label, onClick }: { on: boolean; label: string; onClick: () => void }) {
  return (
    <button type="button" className={on ? 'voice-mic is-on' : 'voice-mic'} aria-label={on ? 'Stop listening' : label}
      onClick={(e) => {
        // Safari doesn't focus a tapped button; the keyboard then had nowhere to go on from.
        e.currentTarget.focus()
        onClick()
      }}
    >
      <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" aria-hidden="true" focusable="false">
        <rect x="9" y="3" width="6" height="11" rx="3" fill={on ? 'currentColor' : 'none'} />
        <path d="M5.5 11.5a6.5 6.5 0 0 0 13 0M12 18v3" />
      </svg>
    </button>
  )
}

const BARS = [10, 18, 30, 22, 40, 46, 28, 38, 24, 34, 16, 26, 12]
function Wave() {
  return (
    <span className="voice-wave" aria-hidden="true">
      {BARS.map((h, i) => <span key={i} style={{ height: `${String((h / 46) * 100)}%`, animationDelay: `${String(i * -130)}ms` }} />)}
    </span>
  )
}

function LanguageChoice({ language, onChange }: { language: Language; onChange: (language: Language) => void }) {
  const name = useId()
  return (
    <span className="voice-language" role="radiogroup" aria-label="Speak in">
      {LANGUAGES.map((l) => (
        <label key={l.language} lang={l.language}>
          <input type="radio" name={name} checked={l.language === language} onChange={() => onChange(l.language)} /> {l.name}
        </label>
      ))}
    </span>
  )
}

const EXAMPLES: Record<Language, string[]> = {
  en: ['I’m on page 150 of Emma', 'I finished Emma', 'Add Dune to read', 'Where is Piranesi?'],
  pt: ['Estou na página 150 de Emma', 'Acabei Emma', 'Adiciona Dune para ler', 'Onde está Piranesi?'],
}

type WhileListening = { language: Language; onLanguage: (language: Language) => void; onStop: () => void }

/** Listening, in one line: for a text, and for a search with its results. */
export function ListeningStrip({ language, onLanguage, onStop }: WhileListening) {
  return (
    <div className="voice-strip" data-voice>
      <Wave />
      <span role="status">Listening…</span>
      <LanguageChoice language={language} onChange={onLanguage} />
      <button type="button" onClick={onStop}>Stop</button>
    </div>
  )
}

/** What the search shows until something is said: what can be said, the language and Stop. */
export function ListeningPanel({ language, onLanguage, onStop }: WhileListening) {
  return (
    <div className="voice-listening" data-voice>
      <Wave />
      <div role="status"><h2>Listening…</h2></div>
      <p>Say a title or an author, or:</p>
      <ul lang={language}>{EXAMPLES[language].map((e) => <li key={e}>“{e}”</li>)}</ul>
      <div className="voice-row">
        <LanguageChoice language={language} onChange={onLanguage} />
        <button type="button" onClick={onStop}>Stop</button>
      </div>
    </div>
  )
}
