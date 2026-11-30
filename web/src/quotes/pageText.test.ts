import { describe, expect, it } from 'vitest'
import { nearestWord, passage, tidyPageText, type PageWord } from './pageText'

/** Words laid out as on a page: each line 30 high, each word 40 wide with 10 between; an empty line starts a new paragraph. */
function words(lines: string[][]): PageWord[] {
  const out: PageWord[] = []
  let paragraph = 0
  let line = 0
  lines.forEach((ws, row) => {
    if (ws.length === 0) {
      paragraph++
      return
    }
    ws.forEach((text, col) => {
      const x0 = col * 50
      const y0 = row * 30
      out.push({ text, box: { x0, y0, x1: x0 + 40, y1: y0 + 20 }, line, paragraph })
    })
    line++
  })
  return out
}

const page = words([['o', 'rei', 'construc-'], ['tion'], [], ['Fim.']])
const at = (text: string) => page.findIndex((w) => w.text === text)

describe('tidying the text of a page (as the app)', () => {
  it('linesBrokenByThePageAreJoined', () => {
    expect(tidyPageText('Era uma vez um rei que fez\npromessa de levantar um\n  convento em Mafra.\n')).toBe(
      'Era uma vez um rei que fez promessa de levantar um convento em Mafra.',
    )
  })

  it('paragraphsAreKept', () => {
    expect(tidyPageText('First paragraph\nhere.\n\n\nSecond\none.')).toBe('First paragraph here.\n\nSecond one.')
  })

  it('aWordHyphenatedAcrossLinesIsPutBackTogether', () => {
    expect(tidyPageText('the construc-\ntion of the convent')).toBe('the construction of the convent')
    expect(tidyPageText('Lisboa-\nMafra and so -\non')).toBe('Lisboa- Mafra and so - on')
  })

  it('windowsLineEndsAndBlankTextAreHandled', () => {
    expect(tidyPageText('one\r\ntwo')).toBe('one two')
    expect(tidyPageText(' \n \n')).toBe('')
  })
})

describe('a passage of a page', () => {
  it('aPassageIsTheWordsBetweenTheTwoTapped', () => {
    expect(passage(page, at('rei'), at('tion'))).toBe('rei construction')
  })

  it('aPassageTappedBackwardsIsTheSame', () => {
    expect(passage(page, at('tion'), at('rei'))).toBe(passage(page, at('rei'), at('tion')))
  })

  it('aPassageAcrossParagraphsKeepsTheBreak', () => {
    expect(passage(page, at('tion'), at('Fim.'))).toBe('tion\n\nFim.')
  })

  it('aTapOnAWordPicksIt', () => {
    expect(nearestWord(page, 60, 10)).toBe(at('rei'))
  })

  it('aTapBesideTheWordsPicksTheNearest', () => {
    // Right of the last word on the second line.
    expect(nearestWord(page, 60, 45)).toBe(at('tion'))
    // Far below everything.
    expect(nearestWord(page, 5, 900)).toBe(at('Fim.'))
    expect(nearestWord([], 5, 5)).toBe(-1)
  })
})
