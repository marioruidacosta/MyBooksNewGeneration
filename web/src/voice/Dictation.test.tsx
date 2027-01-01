import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { Dictation, joined } from './Dictation'
import { FakeRecognition, fakeSpeech } from './fakeSpeech'

const onDone = vi.fn()
function Notes({ start = '', limit }: { start?: string; limit?: number }) {
  const [text, setText] = useState(start)
  return (
    <Dictation label="Speak your notes" value={text} limit={limit} onChange={setText} onDone={() => onDone(text)}>
      <textarea aria-label="Notes" value={text} onChange={(e) => setText(e.target.value)} />
    </Dictation>
  )
}
const box = () => screen.getByRole('textbox', { name: 'Notes' })
const mic = () => screen.getByRole('button', { name: 'Speak your notes' })

beforeEach(() => {
  localStorage.clear()
  onDone.mockClear()
  fakeSpeech()
})
afterEach(() => vi.unstubAllGlobals())

describe('a text box with a microphone', () => {
  it('theWordsAppearAsTheyAreSaidAfterWhatIsThere', async () => {
    const user = userEvent.setup()
    render(<Notes start="A slow start." />)
    await user.click(mic())
    FakeRecognition.last.partly('the ending')
    expect(box()).toHaveValue('A slow start. The ending')
    FakeRecognition.last.say('the ending stays with me')
    expect(box()).toHaveValue('A slow start. The ending stays with me')
  })
  it('itGoesOnAfterAPauseUntilStopped', async () => {
    const user = userEvent.setup()
    render(<Notes />)
    await user.click(mic())
    FakeRecognition.last.say('read it again')
    FakeRecognition.last.partly('before Thursday')
    expect(FakeRecognition.all).toHaveLength(2)
    await user.click(screen.getByRole('button', { name: 'Stop' }))
    expect(box()).toHaveValue('Read it again before Thursday')
    expect(mic()).toBeInTheDocument()
    expect(onDone).toHaveBeenLastCalledWith('Read it again before Thursday')
  })
  it('everyPhraseIsAddedAlsoAfterOneNotUnderstood', async () => {
    const user = userEvent.setup()
    render(<Notes />)
    await user.click(mic())
    FakeRecognition.last.results(['read it again', true])
    FakeRecognition.last.results(['read it again', true], ['', true])
    FakeRecognition.last.results(['read it again', true], ['', true], ['before Thursday', true])
    expect(box()).toHaveValue('Read it again before Thursday')
    expect(screen.getByText('Listening…')).toBeInTheDocument()
  })
  it('whatIsTypedMeanwhileStays', async () => {
    const user = userEvent.setup()
    render(<Notes />)
    await user.click(mic())
    FakeRecognition.last.say('first')
    await user.type(box(), ' typed')
    FakeRecognition.last.say('second')
    expect(box()).toHaveValue('First typed second')
  })
  it('anotherLanguageStartsAgainAndIsRemembered', async () => {
    const user = userEvent.setup()
    render(<Notes />)
    await user.click(mic())
    const english = FakeRecognition.last
    await user.click(screen.getByRole('radio', { name: 'Português' }))
    expect(english.aborted).toBe(true)
    expect(FakeRecognition.last.lang).toBe('pt-PT')
    await user.click(screen.getByRole('button', { name: 'Stop' }))
    await user.click(mic())
    expect(FakeRecognition.last.lang).toBe('pt-PT')
  })
  it('itNeverGoesPastTheLimit', async () => {
    const user = userEvent.setup()
    render(<Notes limit={10} />)
    await user.click(mic())
    FakeRecognition.last.say('far too many words')
    expect(box()).toHaveValue('Far too ma')
  })
  it('aMicrophoneNotAllowedIsSaid', async () => {
    const user = userEvent.setup()
    render(<Notes />)
    await user.click(mic())
    FakeRecognition.last.fail('not-allowed')
    expect(screen.getByRole('alert')).toHaveTextContent("The microphone isn't allowed")
  })
  it('leavingStopsListening', async () => {
    const user = userEvent.setup()
    const { unmount } = render(<Notes />)
    await user.click(mic())
    unmount()
    expect(FakeRecognition.last.aborted).toBe(true)
  })
  it('aBrowserThatCantListenHasNoMicrophone', () => {
    vi.unstubAllGlobals()
    render(<Notes />)
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
    expect(box()).toBeInTheDocument()
  })
})

describe('joining what is said', () => {
  it.each([
    ['', 'hello', 'Hello'],
    ['I think', 'so too', 'I think so too'],
    ['Done.', 'next one', 'Done. Next one'],
    ['A line\n', 'another', 'A line\nAnother'],
  ])('"%s" and "%s"', (before, said, all) => expect(joined(before, said)).toBe(all))
})
