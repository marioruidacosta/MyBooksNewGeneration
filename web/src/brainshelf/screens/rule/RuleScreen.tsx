import { useState } from 'react'
import { useBrainshelf } from '../../services'
import { PuzzleChrome } from '../../app/PuzzleChrome'
import { ItemLine } from '../puzzle/ItemLine'
import type { PuzzleScreenProps } from '../puzzle/puzzleProps'
import { usePuzzleActions } from '../puzzle/usePuzzleActions'

/** The server refuses a 51st test with a plain bad request. */
const MAX_TESTS = 50

function ItemList({ items }: { items: { item: string; fits: boolean }[] }) {
  return (
    <ul className="bs-chips">
      {items.map((t, i) => (
        <ItemLine key={`${i}-${t.item}`} fits={t.fits} item={t.item} />
      ))}
    </ul>
  )
}

export function RuleScreen({ date, puzzle, apply, reload }: PuzzleScreenProps<'secret_rule'>) {
  const { play } = useBrainshelf()
  const { busy, error, act, inputChanged, onHint, onGiveUp, onRetry } = usePuzzleActions(date, 'secret_rule', apply, reload)
  const [item, setItem] = useState('')
  const [classifying, setClassifying] = useState(false)
  const [answers, setAnswers] = useState<(boolean | null)[]>([])

  const { attempt } = puzzle
  const { checkItems, examples, domain } = puzzle.public
  const playing = attempt.status === 'playing'
  const tests = attempt.tests ?? []
  const testsLeft = tests.length < MAX_TESTS
  const canTest = playing && !busy && item.trim() !== '' && testsLeft
  const chosen = checkItems.map((_, i) => answers[i] ?? null)
  const canSubmit = playing && !busy && chosen.length > 0 && chosen.every((a) => a !== null)
  const invalidItem = error?.code === 'INVALID_ITEM'

  const test = () => {
    const value = item.trim()
    if (!canTest) return
    // The item is only dropped once the server took it, and only if it was not edited meanwhile.
    void act(async () => {
      apply(await play.ruleTest(date, value))
      setItem((current) => (current.trim() === value ? '' : current))
    })
  }
  const classify = () => {
    if (!canSubmit) return
    void act(async () => apply(await play.ruleClassify(date, chosen.map((a) => a === true))))
  }
  const answer = (index: number, fits: boolean) => {
    setAnswers(chosen.map((a, i) => (i === index ? fits : a)))
    inputChanged()
  }

  const correct = attempt.explanation?.kind === 'secret_rule' ? attempt.explanation.answers : null

  return (
    <PuzzleChrome kind="secret_rule" puzzle={puzzle} date={date} busy={busy} error={invalidItem ? null : error} onHint={onHint} onGiveUp={onGiveUp} onRetry={onRetry}>
      {invalidItem && (
        <p role="status" className="error-text">Not a valid item — it didn't count</p>
      )}
      <h2>Examples</h2>
      <ItemList items={examples} />
      {playing && !classifying && (
        <>
          <div className="fieldset">
            <label htmlFor="rule-item" className="field-label">Test an item</label>
            <input
              id="rule-item"
              className="field"
              type="text"
              inputMode={domain === 'number' ? 'numeric' : 'text'}
              autoCapitalize="none"
              autoComplete="off"
              value={item}
              onChange={(e) => {
                setItem(e.target.value)
                inputChanged()
              }}
              onKeyDown={(e) => {
                if (e.key === 'Enter') test()
              }}
            />
          </div>
          <div className="row">
            <button type="button" className="btn" disabled={!canTest} onClick={test}>Test</button>
          </div>
          {!testsLeft && <p className="soft">No tests left. Choose I know it.</p>}
        </>
      )}
      {(playing || tests.length > 0) && !(playing && classifying) && (
        <>
          <h2>{`${tests.length} ${tests.length === 1 ? 'test' : 'tests'}`}</h2>
          <ItemList items={tests} />
        </>
      )}
      {playing && !classifying && (
        <div className="row">
          <button type="button" className="btn btn-outline" onClick={() => setClassifying(true)}>I know the rule <span aria-hidden="true">→</span></button>
        </div>
      )}
      {playing && classifying && (
        <>
          <h2>Which of these fit the rule?</h2>
          {checkItems.map((check, i) => (
            <div key={`${i}-${check}`} className="fieldset" role="group" aria-label={check}>
              <p>{check}</p>
              <div className="row">
                <button type="button" className="token bs-yes" aria-pressed={chosen[i] === true} disabled={busy} onClick={() => answer(i, true)}>Fits</button>
                <button type="button" className="token bs-no" aria-pressed={chosen[i] === false} disabled={busy} onClick={() => answer(i, false)}>Doesn't fit</button>
              </div>
            </div>
          ))}
          <div className="row">
            <button type="button" className="btn" disabled={!canSubmit} onClick={classify}>Submit answers</button>
            <button type="button" className="btn btn-outline" onClick={() => setClassifying(false)}>Back to testing</button>
          </div>
        </>
      )}
      {!playing && correct && (
        <>
          <h2>Correct answers</h2>
          <ItemList items={checkItems.map((c, i) => ({ item: c, fits: correct[i] }))} />
        </>
      )}
    </PuzzleChrome>
  )
}
