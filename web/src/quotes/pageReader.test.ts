import { describe, expect, it, vi } from 'vitest'
import { pageReaderWith, type CreateWorker } from './pageReader'

describe('the page reader', () => {
  it('aLanguageThatCantDownloadFailsInsteadOfHanging', async () => {
    // tesseract.js 5 never settles createWorker when a language fails to load; it calls errorHandler instead.
    const createWorker: CreateWorker = (_langs, _oem, options) => {
      setTimeout(() => options.errorHandler(new Error('Network error while fetching por')), 0)
      return new Promise(() => {})
    }
    await expect(pageReaderWith(createWorker, 60_000)).rejects.toThrow('Network error while fetching por')
  })

  it('aReadAsksOnlyForTheWordsAndLetsThePictureGo', async () => {
    const canvas = document.createElement('canvas')
    canvas.width = 100
    canvas.height = 50
    const recognize = vi.fn(async () => ({
      data: { paragraphs: [{ lines: [{ words: [{ text: ' olá ', bbox: { x0: 1, y0: 2, x1: 3, y1: 4 } }] }] }] },
    }))
    const createWorker: CreateWorker = async () => ({ recognize, terminate: async () => {} })
    const reader = await pageReaderWith(createWorker, 1000, async () => canvas)
    const read = await reader.read(new Blob(['jpeg']))
    expect(read.size).toEqual({ width: 100, height: 50 })
    expect(read.words).toEqual([{ text: 'olá', box: { x0: 1, y0: 2, x1: 3, y1: 4 }, line: 0, paragraph: 0 }])
    // Only the words (no hOCR or TSV pages to build), and the picture's memory let go (iOS counts canvas memory).
    expect(recognize).toHaveBeenCalledWith(canvas, {}, { blocks: true, text: false, hocr: false, tsv: false })
    expect(canvas.width).toBe(0)
  })

  it('aReaderThatNeverStartsTimesOut', async () => {
    const createWorker: CreateWorker = () => new Promise(() => {})
    await expect(pageReaderWith(createWorker, 20)).rejects.toThrow('the reader took too long to start')
  })
})
