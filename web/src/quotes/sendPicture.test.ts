import { afterEach, describe, expect, it, vi } from 'vitest'
import { pictureFileName, sendPicture } from './sendPicture'

const file = new File(['png'], 'A Relíquia-quote.png', { type: 'image/png' })

afterEach(() => vi.restoreAllMocks())

describe('sendPicture', () => {
  it('sendSharesWithoutWaiting', () => {
    const share = vi.fn().mockResolvedValue(undefined)
    void sendPicture(file, { canShare: () => true, share })
    // Safari only shares straight from the tap: nothing may be awaited before.
    expect(share).toHaveBeenCalledWith({ files: [file] })
  })

  it('sharedSaysShared', async () => {
    expect(await sendPicture(file, { canShare: () => true, share: vi.fn().mockResolvedValue(undefined) })).toBe('shared')
  })

  it('cancellingIsNotAnError', async () => {
    const share = vi.fn().mockRejectedValue(new DOMException('Share canceled', 'AbortError'))
    expect(await sendPicture(file, { canShare: () => true, share })).toBe('cancelled')
  })

  it('otherFailuresAreThrown', async () => {
    const share = vi.fn().mockRejectedValue(new Error('boom'))
    await expect(sendPicture(file, { canShare: () => true, share })).rejects.toThrow('boom')
  })

  it('withoutShareItDownloads', async () => {
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:x'), revokeObjectURL: vi.fn() }))
    const clicked: HTMLAnchorElement[] = []
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
      clicked.push(this)
    })
    expect(await sendPicture(file, {})).toBe('saved')
    expect(clicked).toHaveLength(1)
    expect(clicked[0].download).toBe('A Relíquia-quote.png')
    expect(clicked[0].href).toBe('blob:x')
  })

  it('fileNameIsSafe', () => {
    expect(pictureFileName('A Relíquia')).toBe('A Relíquia-quote.png')
    expect(pictureFileName('AC/DC: Why?')).toBe('ACDC Why-quote.png')
    expect(pictureFileName('///')).toBe('quote-quote.png')
    expect(pictureFileName('x'.repeat(100))).toBe(`${'x'.repeat(60)}-quote.png`)
  })
})
