import { useState } from 'react'
import { PuzzleChrome } from '../../app/PuzzleChrome'
import { useBrainshelf } from '../../services'
import type { PuzzleScreenProps } from '../puzzle/puzzleProps'
import { usePuzzleActions } from '../puzzle/usePuzzleActions'
import { Glyph } from './Glyph'

/** The server ends the attempt on the 5th wrong answer (supabase/functions/play/handler.ts). */
const MAX_WRONG_TRIES = 5

function GlyphRow({ glyphs }: { glyphs: number[] }) {
  return (
    <div className="glyph-row">
      {glyphs.map((g, i) => (
        <Glyph key={i} glyph={g} size={44} />
      ))}
    </div>
  )
}

export function GlyphScreen({ date, puzzle, apply, reload }: PuzzleScreenProps<'glyph'>) {
  const { play } = useBrainshelf()
  const { busy, error, act, inputChanged, onHint, onGiveUp, onRetry } = usePuzzleActions(date, 'glyph', apply, reload)
  const [answer, setAnswer] = useState<string[]>([])
  /** The last check was wrong; cleared as soon as the answer changes. */
  const [lastWrong, setLastWrong] = useState(false)

  const { attempt } = puzzle
  const playing = attempt.status === 'playing'
  const canEdit = playing && !busy
  const triesLeft = Math.max(0, MAX_WRONG_TRIES - (attempt.wrongTries ?? 0))

  const edit = (next: string[]) => {
    if (!canEdit) return
    setAnswer(next)
    setLastWrong(false)
    inputChanged()
  }
  const check = () => {
    if (!canEdit || answer.length === 0) return
    void act(async () => {
      const result = await play.glyphSubmit(date, answer)
      apply(result)
      if (result.verdict?.type === 'correct') setLastWrong(!result.verdict.correct)
    })
  }

  const hint = attempt.hint?.type === 'glyph' ? attempt.hint : null
  const dictionary = attempt.explanation?.kind === 'glyph' ? attempt.explanation.dictionary : null

  return (
    <PuzzleChrome kind="glyph" puzzle={puzzle} date={date} busy={busy} error={error} onHint={onHint} onGiveUp={onGiveUp} onRetry={onRetry}>
      <h2>Examples</h2>
      {puzzle.public.examples.map((example, i) => (
        <div key={i} className="glyph-pair bs-panel">
          <GlyphRow glyphs={example.glyphs} />
          <p>{example.english.join(' ')}</p>
        </div>
      ))}
      <h2>Translate this</h2>
      <GlyphRow glyphs={puzzle.public.target} />
      {hint && (
        <div className="glyph-meaning">
          <Glyph glyph={hint.glyph} size={40} color="var(--glyph-accent)" />
          <p>{`= ${hint.meaning}`}</p>
        </div>
      )}
      {playing && (
        <>
          <h2>Your translation</h2>
          <div className="bs-slots">
            {answer.length === 0 && <p className="soft">Tap words below to build it</p>}
            {answer.map((word, i) => (
              <button key={i} type="button" className="token bs-word" aria-label={`Remove ${word}`} disabled={!canEdit} onClick={() => edit(answer.filter((_, j) => j !== i))}>
                {word}
              </button>
            ))}
          </div>
          {lastWrong && (
            <p role="status" className="error-text">{`Not quite — ${triesLeft} of ${MAX_WRONG_TRIES} tries left`}</p>
          )}
          <h2>Words</h2>
          <div className="row wrap">
            {puzzle.public.tiles.map((tile) => (
              <button key={tile} type="button" className={answer.includes(tile) ? 'token bs-word bs-word--used' : 'token bs-word'} disabled={!canEdit} onClick={() => edit([...answer, tile])}>
                {tile}
              </button>
            ))}
          </div>
          <div className="row">
            <button type="button" className="btn" disabled={!canEdit || answer.length === 0} onClick={check}>Check</button>
          </div>
        </>
      )}
      {!playing && dictionary && (
        <>
          <h2>The dictionary</h2>
          <div className="row wrap">
            {Object.entries(dictionary).map(([word, shape]) => (
              <div key={word} className="glyph-meaning">
                <Glyph glyph={shape} size={36} />
                <span>{word}</span>
              </div>
            ))}
          </div>
        </>
      )}
    </PuzzleChrome>
  )
}
