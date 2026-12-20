import { useState } from 'react'
import { PuzzleChrome } from '../../app/PuzzleChrome'
import { useMotion } from '../../arcade/motion'
import { useBrainshelf } from '../../services'
import { addWord, bridgeDraft, canAdd, isComplete, lastWord, links, undo } from '../../core/bridgeDraft'
import type { BridgeDraft } from '../../core/bridgeDraft'
import type { PuzzleScreenProps } from '../puzzle/puzzleProps'
import { usePuzzleActions } from '../puzzle/usePuzzleActions'
import { useWords } from './useWords'

const normalise = (word: string) => word.trim().toLowerCase()

/** What the last link or chain check said. A rejection is free. */
function rejectionText(reason: string | null): string {
  switch (reason) {
    case 'too_long':
      return 'That chain has too many links. Undo a word and try again.'
    case 'broken_link':
    case 'unknown_word':
    case 'repeated_word':
      return "A link in that chain didn't hold. Undo a word and try again."
    default:
      return 'That chain was rejected. Undo a word and try again.'
  }
}

function WordCard({ label, word, reached = false }: { label?: string; word: string; reached?: boolean }) {
  return (
    <div className={reached ? 'word-card reached' : 'word-card'}>
      {label && <span className="label">{label}</span>}
      <span className="word">{word}</span>
    </div>
  )
}

export function BridgeScreen({ date, puzzle, apply, reload }: PuzzleScreenProps<'bridge'>) {
  const { play } = useBrainshelf()
  const { busy, error, act, retryAs, inputChanged, onHint, onGiveUp, onRetry } = usePuzzleActions(date, 'bridge', apply, reload)
  const { start, target, maxLinks } = puzzle.public
  const index = useWords(puzzle.attempt.status === 'playing')
  const motion = useMotion()
  const [draft, setDraft] = useState<BridgeDraft>(() => bridgeDraft(start, target))
  const [input, setInput] = useState('')
  const [message, setMessage] = useState<string | null>(null)

  const playing = puzzle.attempt.status === 'playing'
  const canEdit = playing && !busy
  const word = normalise(input)
  const suggestions = (index?.suggest(input) ?? []).filter((w) => !draft.words.includes(w))

  const edit = (text: string) => {
    if (!canEdit) return
    setInput(text)
    setMessage(null)
    inputChanged()
  }

  const add = () => {
    if (!canEdit || !canAdd(draft) || word === '') return
    if (draft.words.includes(word)) {
      setMessage(`${word} is already in your chain`)
      return
    }
    const from = lastWord(draft)
    void act(async () => {
      const result = await play.bridgeLink(date, from, word)
      apply(result)
      const verdict = result.verdict?.type === 'link' ? result.verdict.result : null
      if (verdict === 'valid') {
        const next = addWord(draft, word)
        setDraft(next)
        setInput('')
        setMessage(null)
        if (isComplete(next)) {
          // The link is in; if the chain check fails, Retry checks the chain again instead of re-adding the word.
          retryAs(() => submit(next))
          await submit(next)
        }
      } else if (verdict === 'invalid') {
        // The typed word stays so the player can fix it.
        setMessage(`No link between ${from} and ${word} — try another word`)
      } else if (verdict === 'unknown_word') {
        setMessage('Not in the word list')
      } else {
        setMessage("Couldn't check that link — try again")
      }
    })
  }

  const submit = async (chain: BridgeDraft) => {
    const result = await play.bridgeSubmit(date, chain.words)
    apply(result)
    const chainVerdict = result.verdict?.type === 'chain' ? result.verdict : null
    setMessage(chainVerdict && !chainVerdict.ok ? rejectionText(chainVerdict.reason) : null)
  }

  const takeBack = () => {
    if (!canEdit || links(draft) === 0) return
    setDraft(undo(draft))
    setMessage(null)
    inputChanged()
  }

  const full = playing && !canAdd(draft) && !isComplete(draft)
  const inChain = draft.words.slice(1).filter((w) => w !== draft.target)

  return (
    <PuzzleChrome kind="bridge" puzzle={puzzle} date={date} busy={busy} error={error} onHint={onHint} onGiveUp={onGiveUp} onRetry={onRetry}>
      <h2>{`${links(draft)} / ${maxLinks} links`}</h2>
      <div className="bs-chain">
        <WordCard label="Start" word={draft.start} />
        {inChain.map((w) => (
          <WordCard key={w} word={w} />
        ))}
        {playing && !isComplete(draft) && <div className={motion ? 'bs-gap bs-pulse' : 'bs-gap'} aria-hidden="true">?</div>}
        <WordCard label="Target" word={draft.target} reached={isComplete(draft)} />
      </div>
      {playing && (
        <form
          className="puzzle"
          style={{ padding: 0 }}
          onSubmit={(e) => {
            e.preventDefault()
            add()
          }}
        >
          {message && <p role="status" className="error-text">{message}</p>}
          {full && <p>No links left. Undo a word to try another way.</p>}
          <div className="fieldset">
            <label htmlFor="bridge-word" className="field-label">Next word</label>
            <input
              id="bridge-word"
              className="field"
              type="text"
              autoCapitalize="none"
              autoCorrect="off"
              autoComplete="off"
              spellCheck={false}
              enterKeyHint="done"
              value={input}
              readOnly={busy}
              onChange={(e) => edit(e.target.value)}
            />
          </div>
          <div className="row wrap">
            {suggestions.map((s) => (
              <button key={s} type="button" className="token" disabled={!canEdit} onClick={() => edit(s)}>
                {s}
              </button>
            ))}
          </div>
          <div className="row">
            <button type="submit" className="btn" disabled={!canEdit || !canAdd(draft) || word === ''}>Add</button>
            <button type="button" className="btn btn-outline" disabled={!canEdit || links(draft) === 0} onClick={takeBack}>Undo</button>
          </div>
        </form>
      )}
    </PuzzleChrome>
  )
}
