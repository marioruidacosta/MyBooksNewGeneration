import { act, fireEvent, renderHook, screen, waitFor, within } from '@testing-library/react'
import { finishChecks, playArea } from '../puzzle/finishChecks'
import type { ReactNode } from 'react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { GameError } from '../../api/play'
import type { ActionResult, AttemptView, DayView, PuzzleView } from '../../api/types'
import { attempt, playWith } from '../../test-fakes'
import { Harness } from '../../test-harness'
import { renderAt } from '../../test-render'
import { useShelf } from './useShelf'

const DATE = '2026-12-14'
const BOOKS = [
  { id: 's1', title: 'Alpha', author: 'Ann' },
  { id: 's2', title: 'Beta', author: 'Ben' },
  { id: 's3', title: 'Gamma', author: 'Gus' },
  { id: 's4', title: 'Delta', author: 'Dee' },
  { id: 's5', title: 'Epsilon', author: 'Eve' },
]
const IDS = BOOKS.map((b) => b.id)

type ShelfPuzzle = Extract<PuzzleView, { kind: 'shelf_order' }>

function puzzleWith(extra: Partial<AttemptView> = {}, status: 'playing' | 'solved' = 'playing'): ShelfPuzzle {
  return { kind: 'shelf_order', difficulty: 3, attempt: attempt(status, status === 'solved' ? 80 : 0, extra), public: { books: BOOKS } }
}

const day = (p: PuzzleView): DayView => ({ date: DATE, puzzles: [p] })

function renderScreen(play: ReturnType<typeof playWith>) {
  return renderAt(`/play/${DATE}/shelf_order`, { play: play })
}

/** The titles on screen, top to bottom. */
const shown = () => screen.getAllByRole('listitem').map((li) => li.getAttribute('data-book'))
const card = (title: string) => screen.getByRole('listitem', { name: new RegExp(`^${title} by`) })
const moveDown = (title: string) => fireEvent.click(within(card(title)).getByRole('button', { name: /^Move down/ }))
const moveUp = (title: string) => fireEvent.click(within(card(title)).getByRole('button', { name: /^Move up/ }))

const wrongTry = (order: string[], positions: boolean[]): ActionResult => ({
  attempt: attempt('playing', 0, { tries: [{ order, positions }] }),
  verdict: { type: 'shelf', correct: false, positions },
})

describe('ShelfScreen', () => {
  it("starts in the server's order", async () => {
    renderScreen(playWith(day(puzzleWith())))
    expect(await screen.findByText('4 of 4 left')).toBeInTheDocument()
    expect(shown()).toEqual(IDS)
    expect(screen.getByText('Oldest')).toBeInTheDocument()
    expect(screen.getByText('Newest')).toBeInTheDocument()
    expect(card('Beta')).toHaveAccessibleName('Beta by Ben, position 2 of 5')
  })

  it('starts from the last try when there is one', async () => {
    const order = ['s2', 's1', 's3', 's4', 's5']
    renderScreen(playWith(day(puzzleWith({ tries: [{ order, positions: [false, false, true, true, true] }] }))))
    await screen.findByText('3 of 4 left')
    expect(shown()).toEqual(order)
  })

  it('move up skips a locked book', async () => {
    // s2 is locked in slot 1: the book in slot 2 moves past it to slot 0.
    renderScreen(playWith(day(puzzleWith({ hint: { type: 'lock', book: 's2', position: 1 }, hintUsed: true }))))
    await screen.findByText('4 of 4 left')
    expect(card('Beta')).toHaveAccessibleName('Beta by Ben, position 2 of 5, locked by the hint')
    expect(within(card('Beta')).queryByRole('button', { name: /^Move/ })).not.toBeInTheDocument()
    moveUp('Gamma')
    expect(shown()).toEqual(['s3', 's2', 's1', 's4', 's5'])
    expect(within(card('Gamma')).queryByRole('button', { name: /^Move up/ })).not.toBeInTheDocument()
  })

  it('the first and last book have only one move button', async () => {
    renderScreen(playWith(day(puzzleWith())))
    await screen.findByText('4 of 4 left')
    expect(within(card('Alpha')).queryByRole('button', { name: /^Move up/ })).not.toBeInTheDocument()
    expect(within(card('Alpha')).getByRole('button', { name: /^Move down/ })).toBeInTheDocument()
    expect(within(card('Epsilon')).queryByRole('button', { name: /^Move down/ })).not.toBeInTheDocument()
  })

  it('a wrong try marks positions', async () => {
    const submitted = ['s2', 's1', 's3', 's4', 's5']
    const shelfSubmit = vi.fn().mockResolvedValue(wrongTry(submitted, [false, false, true, true, true]))
    renderScreen(playWith(day(puzzleWith()), { shelfSubmit }))
    await screen.findByText('4 of 4 left')
    moveDown('Alpha')
    fireEvent.click(screen.getByRole('button', { name: 'Check order' }))
    expect(await screen.findByText('3 of 4 left')).toBeInTheDocument()
    expect(shelfSubmit).toHaveBeenCalledWith(DATE, submitted)
    expect(card('Gamma')).toHaveAccessibleName('Gamma by Gus, position 3 of 5, in the right place')
    expect(card('Alpha')).toHaveAccessibleName('Alpha by Ann, position 2 of 5')
  })

  it('marks clear after a move', async () => {
    const order = ['s2', 's1', 's3', 's4', 's5']
    renderScreen(playWith(day(puzzleWith({ tries: [{ order, positions: [false, false, true, true, true] }] }))))
    await screen.findByText('3 of 4 left')
    expect(card('Gamma')).toHaveAccessibleName(/in the right place/)
    moveDown('Delta')
    expect(card('Gamma')).not.toHaveAccessibleName(/in the right place/)
    expect(card('Epsilon')).not.toHaveAccessibleName(/in the right place/)
  })

  it('submit is off while the draft is the last tried order', async () => {
    const order = ['s2', 's1', 's3', 's4', 's5']
    renderScreen(playWith(day(puzzleWith({ tries: [{ order, positions: [false, false, true, true, true] }] }))))
    await screen.findByText('3 of 4 left')
    expect(screen.getByRole('button', { name: 'Check order' })).toBeDisabled()
    moveDown('Alpha')
    expect(screen.getByRole('button', { name: 'Check order' })).toBeEnabled()
    moveUp('Alpha')
    expect(screen.getByRole('button', { name: 'Check order' })).toBeDisabled()
  })

  it('ignores a second submit while busy', async () => {
    // Both calls run in one tick, before any re-render, so only the busy guard can stop the second.
    let resolve: (r: ActionResult) => void = () => {}
    const shelfSubmit = vi.fn().mockReturnValue(new Promise<ActionResult>((r) => (resolve = r)))
    const apply = vi.fn()
    const wrapper = ({ children }: { children: ReactNode }) => (
      <Harness play={playWith(day(puzzleWith()), { shelfSubmit })}>{children}</Harness>
    )
    const { result } = renderHook(() => useShelf({ date: DATE, puzzle: puzzleWith(), apply, reload: vi.fn() }), { wrapper })
    act(() => {
      result.current.submit()
      result.current.submit()
    })
    expect(shelfSubmit).toHaveBeenCalledTimes(1)
    await act(async () => resolve(wrongTry(IDS, [true, true, true, true, true])))
    expect(apply).toHaveBeenCalledTimes(1)
  })

  it('keeps the draft when the call fails', async () => {
    const submitted = ['s2', 's1', 's3', 's4', 's5']
    const shelfSubmit = vi.fn().mockRejectedValueOnce(new GameError('NETWORK')).mockResolvedValue(wrongTry(submitted, [false, false, true, true, true]))
    renderScreen(playWith(day(puzzleWith()), { shelfSubmit }))
    await screen.findByText('4 of 4 left')
    moveDown('Alpha')
    fireEvent.click(screen.getByRole('button', { name: 'Check order' }))
    expect(await screen.findByText('No connection. Check your network and try again.')).toBeInTheDocument()
    expect(shown()).toEqual(submitted)
    fireEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByText('3 of 4 left')).toBeInTheDocument()
    expect(shelfSubmit).toHaveBeenCalledTimes(2)
    expect(shelfSubmit).toHaveBeenLastCalledWith(DATE, submitted)
  })

  it('does not replay a failed submit after the draft changed', async () => {
    const shelfSubmit = vi.fn().mockRejectedValue(new GameError('NETWORK'))
    renderScreen(playWith(day(puzzleWith()), { shelfSubmit }))
    await screen.findByText('4 of 4 left')
    moveDown('Alpha')
    fireEvent.click(screen.getByRole('button', { name: 'Check order' }))
    await screen.findByRole('button', { name: 'Try again' })
    moveDown('Beta')
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument()
    expect(shelfSubmit).toHaveBeenCalledTimes(1)
  })

  it('hint locks the book from the reply', async () => {
    const hint = vi.fn().mockResolvedValue({
      attempt: attempt('playing', 0, { hint: { type: 'lock', book: 's5', position: 0 }, hintUsed: true }),
      verdict: null,
    } satisfies ActionResult)
    renderScreen(playWith(day(puzzleWith()), { hint }))
    await screen.findByText('4 of 4 left')
    fireEvent.click(screen.getByRole('button', { name: 'Hint' }))
    await screen.findByLabelText(/Epsilon by Eve, position 1 of 5, locked by the hint/)
    // The locked book swaps with the one that sat in its slot.
    expect(shown()).toEqual(['s5', 's2', 's3', 's4', 's1'])
  })

  it('a finished puzzle shows no lock', async () => {
    const solved = puzzleWith({ hint: { type: 'lock', book: 's2', position: 1 }, hintUsed: true, tries: [{ order: IDS, positions: [true, true, true, true, true] }] }, 'solved')
    renderScreen(playWith(day(solved)))
    await screen.findByRole('listitem', { name: /^Beta by/ })
    expect(screen.queryByLabelText(/locked by the hint/)).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /^Move/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Check order' })).not.toBeInTheDocument()
    expect(screen.queryByText(/of 4 left/)).not.toBeInTheDocument()
  })

  describe('dragging a handle', () => {
    const CAPTURE = ['setPointerCapture', 'releasePointerCapture', 'hasPointerCapture'] as const
    const saved = CAPTURE.map((name) => [name, Object.getOwnPropertyDescriptor(HTMLElement.prototype, name)] as const)

    afterEach(() => {
      vi.unstubAllGlobals()
      for (const [name, descriptor] of saved) {
        if (descriptor) Object.defineProperty(HTMLElement.prototype, name, descriptor)
        else Reflect.deleteProperty(HTMLElement.prototype, name)
      }
    })

    // jsdom has no layout: every card is 50px tall and the list gap is 8px; capture calls are recorded.
    function setup() {
      const captured: string[] = []
      // jsdom has no PointerEvent, so pointerId and clientY would be lost.
      class FakePointerEvent extends MouseEvent {
        pointerId: number
        constructor(type: string, init: PointerEventInit = {}) {
          super(type, init)
          this.pointerId = init.pointerId ?? 0
        }
      }
      vi.stubGlobal('PointerEvent', FakePointerEvent)
      Object.assign(HTMLElement.prototype, {
        setPointerCapture: (id: number) => captured.push(`set${id}`),
        releasePointerCapture: (id: number) => captured.push(`release${id}`),
        hasPointerCapture: () => true,
      })
      return captured
    }
    /** Cards 50px tall, and the list gap as the stylesheet would give it. */
    function layout(gap = '8px') {
      for (const li of screen.getAllByRole('listitem')) li.getBoundingClientRect = () => rect(50)
      ;(document.querySelector('.shelf-list') as HTMLElement).style.rowGap = gap
    }
    const rect = (h: number) => ({ height: h, top: 0, bottom: h, left: 0, right: 100, width: 100, x: 0, y: 0, toJSON: () => ({}) }) as DOMRect

    it('drops after the cards it passed and releases the capture', async () => {
      const captured = setup()
      renderScreen(playWith(day(puzzleWith())))
      await screen.findByText('4 of 4 left')
      layout()
      const handle = within(card('Alpha')).getByTestId('drag-handle')
      fireEvent.pointerDown(handle, { pointerId: 7, clientY: 10 })
      fireEvent.pointerMove(handle, { pointerId: 7, clientY: 10 + 100 })
      fireEvent.pointerUp(handle, { pointerId: 7, clientY: 10 + 100 })
      expect(shown()).toEqual(['s2', 's3', 's1', 's4', 's5'])
      expect(captured).toEqual(['set7', 'release7'])
    })

    it('cancel drops nothing and releases the capture', async () => {
      const captured = setup()
      renderScreen(playWith(day(puzzleWith())))
      await screen.findByText('4 of 4 left')
      layout()
      const handle = within(card('Alpha')).getByTestId('drag-handle')
      fireEvent.pointerDown(handle, { pointerId: 3, clientY: 0 })
      fireEvent.pointerMove(handle, { pointerId: 3, clientY: 200 })
      fireEvent.pointerCancel(handle, { pointerId: 3 })
      expect(shown()).toEqual(IDS)
      expect(captured).toEqual(['set3', 'release3'])
    })

    it('reads the gap between cards from the stylesheet', async () => {
      setup()
      renderScreen(playWith(day(puzzleWith())))
      await screen.findByText('4 of 4 left')
      const handle = within(card('Alpha')).getByTestId('drag-handle')
      // With an 8px gap, 80px passes Beta (needs 29) but not Gamma (needs 87).
      layout('8px')
      fireEvent.pointerDown(handle, { pointerId: 1, clientY: 0 })
      fireEvent.pointerUp(handle, { pointerId: 1, clientY: 80 })
      expect(shown()).toEqual(['s2', 's1', 's3', 's4', 's5'])
      // With no gap, the same 80px from Alpha's new slot passes two cards (needs 25 and 75).
      layout('0px')
      const alpha = within(card('Alpha')).getByTestId('drag-handle')
      fireEvent.pointerDown(alpha, { pointerId: 1, clientY: 0 })
      fireEvent.pointerUp(alpha, { pointerId: 1, clientY: 80 })
      expect(shown()).toEqual(['s2', 's3', 's4', 's1', 's5'])
    })

    it('a drop onto a locked slot stops before it', async () => {
      setup()
      renderScreen(playWith(day(puzzleWith({ hint: { type: 'lock', book: 's3', position: 2 }, hintUsed: true }))))
      await screen.findByText('4 of 4 left')
      layout()
      // Alpha dragged two cards down would land in slot 2, which Gamma holds: it stays in slot 1.
      const handle = within(card('Alpha')).getByTestId('drag-handle')
      fireEvent.pointerDown(handle, { pointerId: 2, clientY: 0 })
      fireEvent.pointerUp(handle, { pointerId: 2, clientY: 100 })
      expect(shown()).toEqual(['s2', 's1', 's3', 's4', 's5'])
    })

    it('a locked book has no handle', async () => {
      setup()
      renderScreen(playWith(day(puzzleWith({ hint: { type: 'lock', book: 's3', position: 2 }, hintUsed: true }))))
      await screen.findByText('4 of 4 left')
      expect(within(card('Gamma')).queryByTestId('drag-handle')).not.toBeInTheDocument()
      expect(within(card('Alpha')).getByTestId('drag-handle')).toBeInTheDocument()
    })

    it('losing the capture ends the drag with no drop', async () => {
      setup()
      renderScreen(playWith(day(puzzleWith())))
      await screen.findByText('4 of 4 left')
      layout()
      const handle = within(card('Alpha')).getByTestId('drag-handle')
      fireEvent.pointerDown(handle, { pointerId: 4, clientY: 0 })
      fireEvent.pointerMove(handle, { pointerId: 4, clientY: 100 })
      expect(card('Alpha')).toHaveClass('lifted')
      fireEvent.lostPointerCapture(handle, { pointerId: 4 })
      expect(card('Alpha')).not.toHaveClass('lifted')
      expect(shown()).toEqual(IDS)
    })

    it('a drag ends when the handles go away mid-gesture', async () => {
      setup()
      let finish: (r: ActionResult) => void = () => {}
      const hint = vi.fn().mockReturnValue(new Promise<ActionResult>((r) => (finish = r)))
      renderScreen(playWith(day(puzzleWith()), { hint }))
      await screen.findByText('4 of 4 left')
      layout()
      const handle = within(card('Alpha')).getByTestId('drag-handle')
      fireEvent.pointerDown(handle, { pointerId: 5, clientY: 0 })
      fireEvent.pointerMove(handle, { pointerId: 5, clientY: 100 })
      fireEvent.click(screen.getByRole('button', { name: 'Hint' }))
      expect(screen.queryByTestId('drag-handle')).not.toBeInTheDocument()
      expect(card('Alpha')).not.toHaveClass('lifted')
      await act(async () => finish({ attempt: attempt('playing', 0, { hintUsed: true }), verdict: null }))
      // A fresh press starts a new drag: the old one is gone.
      layout()
      const again = within(card('Alpha')).getByTestId('drag-handle')
      fireEvent.pointerDown(again, { pointerId: 6, clientY: 0 })
      fireEvent.pointerUp(again, { pointerId: 6, clientY: 60 })
      expect(shown()).toEqual(['s2', 's1', 's3', 's4', 's5'])
    })
  })

  it('a hint that moves a book clears the marks; one that keeps the order keeps them', async () => {
    const order = ['s2', 's1', 's3', 's4', 's5']
    const tried = puzzleWith({ tries: [{ order, positions: [false, false, true, true, true] }] })
    const lockMoving = vi.fn().mockResolvedValue({
      attempt: attempt('playing', 0, { tries: tried.attempt.tries, hint: { type: 'lock', book: 's1', position: 0 }, hintUsed: true }),
      verdict: null,
    } satisfies ActionResult)
    const view = renderScreen(playWith(day(tried), { hint: lockMoving }))
    await screen.findByText('3 of 4 left')
    expect(card('Gamma')).toHaveAccessibleName(/in the right place/)
    fireEvent.click(screen.getByRole('button', { name: 'Hint' }))
    await screen.findByLabelText(/Alpha by Ann, position 1 of 5, locked by the hint/)
    expect(card('Gamma')).not.toHaveAccessibleName(/in the right place/)
    view.unmount()

    const lockInPlace = vi.fn().mockResolvedValue({
      attempt: attempt('playing', 0, { tries: tried.attempt.tries, hint: { type: 'lock', book: 's3', position: 2 }, hintUsed: true }),
      verdict: null,
    } satisfies ActionResult)
    renderScreen(playWith(day(tried), { hint: lockInPlace }))
    await screen.findByText('3 of 4 left')
    fireEvent.click(screen.getByRole('button', { name: 'Hint' }))
    await screen.findByLabelText(/Gamma by Gus, position 3 of 5, in the right place, locked by the hint/)
  })

  it('tells the player how to move a book on the web', async () => {
    renderScreen(playWith(day(puzzleWith())))
    expect(await screen.findByText('Drag a book by its handle, or use the arrows')).toBeInTheDocument()
  })
})

describe('ShelfScreen arcade', () => {
  it('wrong verdict adds the shake class; right adds pop', async () => {
    const positions = [false, false, true, true, true]
    const shelfSubmit = vi.fn()
      .mockResolvedValueOnce(wrongTry(['s2', 's1', 's3', 's4', 's5'], positions))
      .mockResolvedValueOnce({ attempt: attempt('playing', 0, { tries: [] }), verdict: { type: 'shelf', correct: true, positions } })
    renderScreen(playWith(day(puzzleWith()), { shelfSubmit }))
    await screen.findByText('4 of 4 left')
    moveDown('Alpha')
    fireEvent.click(screen.getByRole('button', { name: 'Check order' }))
    await waitFor(() => expect(playArea()).toHaveClass('bs-shake'))
    moveDown('Alpha')
    fireEvent.click(screen.getByRole('button', { name: 'Check order' }))
    await waitFor(() => expect(playArea()).toHaveClass('bs-pop'))
  })

  finishChecks('shelf_order')
})
