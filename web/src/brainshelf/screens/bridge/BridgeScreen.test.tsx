import { fireEvent, screen, waitFor } from '@testing-library/react'
import { finishChecks, playArea } from '../puzzle/finishChecks'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { GameError } from '../../api/play'
import type { ActionResult, DayView, PuzzleView } from '../../api/types'
import { WordIndex } from '../../core/wordIndex'
import { attempt, playWith } from '../../test-fakes'
import { renderAt } from '../../test-render'

const DATE = '2026-12-14'

const words = vi.hoisted(() => ({ index: null as unknown, enabled: [] as boolean[] }))
vi.mock('./useWords', () => ({
  useWords: (enabled = true) => {
    words.enabled.push(enabled)
    return words.index
  },
}))

beforeEach(() => {
  words.enabled = []
  words.index = new WordIndex(['moon', 'moonlight', 'monkey', 'night', 'sea', 'star'], new Set(['moon', 'night']))
})

function bridgePuzzle(): PuzzleView {
  return { kind: 'bridge', difficulty: 4, attempt: attempt(), public: { start: 'sun', target: 'night', maxLinks: 4 } }
}

const day = (p: PuzzleView): DayView => ({ date: DATE, puzzles: [p] })
const link = (result: string): ActionResult => ({ attempt: attempt(), verdict: { type: 'link', result } })

function renderBridge(play: ReturnType<typeof playWith>) {
  return renderAt(`/play/${DATE}/bridge`, { play: play })
}

async function addWord(word: string) {
  fireEvent.change(await screen.findByLabelText('Next word'), { target: { value: word } })
  fireEvent.click(screen.getByRole('button', { name: 'Add' }))
}

describe('BridgeScreen', () => {
  it('bridge: suggestions come from the word list', async () => {
    renderBridge(playWith(day(bridgePuzzle())))
    fireEvent.change(await screen.findByLabelText('Next word'), { target: { value: 'mo' } })
    const names = screen.getAllByRole('button').map((b) => b.textContent)
    expect(names).toEqual(expect.arrayContaining(['moon', 'monkey', 'moonlight']))
    expect(names.indexOf('moon')).toBeLessThan(names.indexOf('monkey'))
    fireEvent.click(screen.getByRole('button', { name: 'monkey' }))
    expect(screen.getByLabelText('Next word')).toHaveValue('monkey')
  })

  it('bridge: undo removes the last word', async () => {
    const bridgeLink = vi.fn().mockResolvedValue(link('valid'))
    renderBridge(playWith(day(bridgePuzzle()), { bridgeLink }))
    await addWord('moon')
    expect(await screen.findByText('1 / 4 links')).toBeInTheDocument()
    expect(bridgeLink).toHaveBeenCalledWith(DATE, 'sun', 'moon')
    expect(screen.getByLabelText('Next word')).toHaveValue('')
    fireEvent.click(screen.getByRole('button', { name: 'Undo' }))
    expect(screen.getByText('0 / 4 links')).toBeInTheDocument()
    expect(screen.queryByText('moon')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Undo' })).toBeDisabled()
  })

  it('bridge: a rejected link keeps the typed word', async () => {
    const bridgeLink = vi.fn().mockResolvedValue(link('invalid'))
    renderBridge(playWith(day(bridgePuzzle()), { bridgeLink }))
    await addWord('star')
    expect(await screen.findByText('No link between sun and star — try another word')).toBeInTheDocument()
    expect(screen.getByLabelText('Next word')).toHaveValue('star')
    expect(screen.getByText('0 / 4 links')).toBeInTheDocument()
  })

  it('bridge: a failed call keeps the typed word and offers Try again', async () => {
    const bridgeLink = vi.fn().mockRejectedValueOnce(new GameError('NETWORK')).mockResolvedValue(link('valid'))
    renderBridge(playWith(day(bridgePuzzle()), { bridgeLink }))
    await addWord('moon')
    expect(await screen.findByText('No connection. Check your network and try again.')).toBeInTheDocument()
    expect(screen.getByLabelText('Next word')).toHaveValue('moon')
    fireEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByText('1 / 4 links')).toBeInTheDocument()
  })

  it('says an unknown word is not in the list, and keeps it', async () => {
    renderBridge(playWith(day(bridgePuzzle()), { bridgeLink: vi.fn().mockResolvedValue(link('unknown_word')) }))
    await addWord('zzzz')
    expect(await screen.findByText('Not in the word list')).toBeInTheDocument()
    expect(screen.getByLabelText('Next word')).toHaveValue('zzzz')
  })

  it('refuses a word already in the chain without calling the server', async () => {
    const bridgeLink = vi.fn().mockResolvedValue(link('valid'))
    renderBridge(playWith(day(bridgePuzzle()), { bridgeLink }))
    await addWord('moon')
    await screen.findByText('1 / 4 links')
    await addWord('moon')
    expect(await screen.findByText('moon is already in your chain')).toBeInTheDocument()
    expect(bridgeLink).toHaveBeenCalledTimes(1)
  })

  it('reaching the target sends the chain', async () => {
    const bridgeLink = vi.fn().mockResolvedValue(link('valid'))
    const bridgeSubmit = vi.fn().mockResolvedValue({
      attempt: attempt('solved', 100),
      verdict: { type: 'chain', ok: true, links: 2, reason: null, at: null },
    })
    renderBridge(playWith(day(bridgePuzzle()), { bridgeLink, bridgeSubmit }))
    await addWord('moon')
    await screen.findByText('1 / 4 links')
    await addWord('night')
    await waitFor(() => expect(bridgeSubmit).toHaveBeenCalledWith(DATE, ['sun', 'moon', 'night']))
    expect(await screen.findByText('Solved')).toBeInTheDocument()
  })

  it('a rejected chain says why and lets the player undo', async () => {
    const bridgeSubmit = vi.fn().mockResolvedValue({
      attempt: attempt(),
      verdict: { type: 'chain', ok: false, links: null, reason: 'broken_link', at: 1 },
    })
    renderBridge(playWith(day(bridgePuzzle()), { bridgeLink: vi.fn().mockResolvedValue(link('valid')), bridgeSubmit }))
    await addWord('night')
    expect(await screen.findByText("A link in that chain didn't hold. Undo a word and try again.")).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Undo' }))
    expect(screen.getByText('0 / 4 links')).toBeInTheDocument()
  })

  it('works without a word list (no suggestions)', async () => {
    words.index = null
    renderBridge(playWith(day(bridgePuzzle())))
    fireEvent.change(await screen.findByLabelText('Next word'), { target: { value: 'mo' } })
    expect(screen.queryByRole('button', { name: 'moon' })).not.toBeInTheDocument()
  })

  it('an edited word after a failed link drops the banner, and the next Add sends the new word', async () => {
    const bridgeLink = vi.fn().mockRejectedValueOnce(new GameError('NETWORK')).mockResolvedValue(link('valid'))
    renderBridge(playWith(day(bridgePuzzle()), { bridgeLink }))
    await addWord('star')
    await screen.findByRole('button', { name: 'Try again' })
    fireEvent.change(screen.getByLabelText('Next word'), { target: { value: 'moon' } })
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Add' }))
    expect(await screen.findByText('1 / 4 links')).toBeInTheDocument()
    expect(bridgeLink).toHaveBeenCalledTimes(2)
    expect(bridgeLink).toHaveBeenLastCalledWith(DATE, 'sun', 'moon')
  })

  it('Try again after a failed chain check sends the chain again, not the last link', async () => {
    const bridgeLink = vi.fn().mockResolvedValue(link('valid'))
    const bridgeSubmit = vi.fn().mockRejectedValueOnce(new GameError('NETWORK')).mockResolvedValue({
      attempt: attempt('solved', 100),
      verdict: { type: 'chain', ok: true, links: 1, reason: null, at: null },
    })
    renderBridge(playWith(day(bridgePuzzle()), { bridgeLink, bridgeSubmit }))
    await addWord('night')
    fireEvent.click(await screen.findByRole('button', { name: 'Try again' }))
    expect(await screen.findByText('Solved')).toBeInTheDocument()
    expect(bridgeLink).toHaveBeenCalledTimes(1)
    expect(bridgeSubmit).toHaveBeenCalledTimes(2)
    expect(bridgeSubmit).toHaveBeenLastCalledWith(DATE, ['sun', 'night'])
  })

  it('Undo after a failed chain check drops the banner and sends nothing', async () => {
    const bridgeLink = vi.fn().mockResolvedValue(link('valid'))
    const bridgeSubmit = vi.fn().mockRejectedValue(new GameError('NETWORK'))
    renderBridge(playWith(day(bridgePuzzle()), { bridgeLink, bridgeSubmit }))
    await addWord('night')
    await screen.findByRole('button', { name: 'Try again' })
    fireEvent.click(screen.getByRole('button', { name: 'Undo' }))
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument()
    expect(screen.getByText('0 / 4 links')).toBeInTheDocument()
    expect(bridgeLink).toHaveBeenCalledTimes(1)
    expect(bridgeSubmit).toHaveBeenCalledTimes(1)
  })

  it('a finished Bridge does not load the word list', async () => {
    const solved = bridgePuzzle()
    solved.attempt = attempt('solved', 100, { explanation: { kind: 'bridge', examplePath: ['sun', 'night'] } })
    renderBridge(playWith(day(solved)))
    await screen.findByText('Solved')
    expect(words.enabled.length).toBeGreaterThan(0)
    expect(words.enabled.every((on) => on === false)).toBe(true)
  })
})

describe('BridgeScreen arcade', () => {
  it('wrong verdict adds the shake class; right adds pop', async () => {
    const bridgeLink = vi.fn().mockResolvedValueOnce(link('invalid')).mockResolvedValueOnce(link('valid'))
    renderBridge(playWith(day(bridgePuzzle()), { bridgeLink }))
    await addWord('moon')
    await waitFor(() => expect(playArea()).toHaveClass('bs-shake'))
    await addWord('moon')
    await waitFor(() => expect(playArea()).toHaveClass('bs-pop'))
  })

  finishChecks('bridge')
})
