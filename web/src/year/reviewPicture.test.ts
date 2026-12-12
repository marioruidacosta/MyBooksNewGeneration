import { afterEach, describe, expect, it, vi } from 'vitest'
import { cardPicture } from './reviewPicture'

// jsdom has no canvas and no text layout: a pretend 2D context that notes the words drawn, and boxes for every word.
function drawnWords(): string[] {
  const words: string[] = []
  const g = new Proxy({ fillText: (w: string) => words.push(w) } as Record<string, unknown>, {
    get: (t, k) => (k in t ? t[k as string] : () => undefined),
    set: () => true,
  })
  vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(g as unknown as CanvasRenderingContext2D)
  vi.spyOn(HTMLCanvasElement.prototype, 'toBlob').mockImplementation((done) => done(new Blob()))
  const box = { left: 0, top: 0, right: 10, bottom: 10, width: 10, height: 10, x: 0, y: 0 } as DOMRect
  Range.prototype.getBoundingClientRect = () => box
  return words
}

function card(html: string): HTMLElement {
  document.body.innerHTML = html
  return document.getElementById('card') as HTMLElement
}

describe('cardPicture', () => {
  afterEach(() => {
    vi.restoreAllMocks()
    document.body.innerHTML = ''
  })

  it('drawsTheWordsOfAPictureLaidOutOffScreen', async () => {
    const words = drawnWords()
    // The picture Share draws sits in a stage hidden from screen readers, the stage itself measured.
    await cardPicture(card('<div id="card" aria-hidden="true"><h2>My 2026 in books</h2></div>'))
    expect(words).toEqual(['My', '2026', 'in', 'books'])
  })

  it('leavesOutWordsHiddenInsideTheCard', async () => {
    const words = drawnWords()
    await cardPicture(card('<div id="card"><p>Shown</p><p aria-hidden="true">Hidden</p></div>'))
    expect(words).toEqual(['Shown'])
  })
})
