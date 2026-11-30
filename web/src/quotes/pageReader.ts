import type { PageWord } from './pageText'

/** Reads the words of a photo of a page, each with its box in the picture it read (of [size]). */
export type PageReader = {
  read(image: Blob): Promise<{ words: PageWord[]; size: { width: number; height: number } }>
  close(): Promise<void>
}

type Box = { x0: number; y0: number; x1: number; y1: number }
/** The part of a tesseract.js worker the page reader uses. */
type Worker = {
  recognize(
    image: HTMLCanvasElement,
    options: object,
    output: { blocks: boolean; text: boolean; hocr: boolean; tsv: boolean },
  ): Promise<{
    data: { paragraphs?: { lines: { words: { text: string; bbox: Box }[] }[] }[] | null }
  }>
  terminate(): Promise<unknown>
}
/** tesseract.js's createWorker, as the page reader calls it. */
export type CreateWorker = (langs: string[], oem: number, options: { errorHandler: (error: unknown) => void }) => Promise<Worker>

/** A phone photo is large and slow to read; text of a page reads well at this size (the longer side, in pixels). */
const MAX_SIDE = 2000
/** How long the reader may take to start (it downloads its language data the first time). */
const START_TIMEOUT_MS = 60_000

/** The photo drawn on a canvas, no larger than [MAX_SIDE]; the browser turns it the way the camera held it. */
async function canvasOf(image: Blob): Promise<HTMLCanvasElement> {
  const url = URL.createObjectURL(image)
  try {
    const img = new Image()
    img.src = url
    await img.decode()
    const scale = Math.min(1, MAX_SIDE / Math.max(img.naturalWidth, img.naturalHeight))
    const canvas = document.createElement('canvas')
    canvas.width = Math.round(img.naturalWidth * scale)
    canvas.height = Math.round(img.naturalHeight * scale)
    canvas.getContext('2d')?.drawImage(img, 0, 0, canvas.width, canvas.height)
    return canvas
  } finally {
    URL.revokeObjectURL(url)
  }
}

/**
 * Starts a worker in Portuguese and English. tesseract.js 5 never settles createWorker when a language can't be
 * fetched (it reports the error to errorHandler instead), so that error, or a start that takes too long, fails it.
 */
function startWorker(createWorker: CreateWorker, timeoutMs: number): Promise<Worker> {
  return new Promise((resolve, reject) => {
    const fail = (e: unknown) => {
      clearTimeout(timer)
      reject(e instanceof Error ? e : new Error(String(e)))
    }
    const timer = setTimeout(() => fail(new Error('the reader took too long to start')), timeoutMs)
    createWorker(['por', 'eng'], 1, { errorHandler: fail }).then((worker) => {
      clearTimeout(timer)
      resolve(worker)
    }, fail)
  })
}

/** The page reader over [createWorker] (drawing photos with [draw]); rejects when the reader can't start. */
export async function pageReaderWith(
  createWorker: CreateWorker,
  timeoutMs = START_TIMEOUT_MS,
  draw: (image: Blob) => Promise<HTMLCanvasElement> = canvasOf,
): Promise<PageReader> {
  const worker = await startWorker(createWorker, timeoutMs)
  return {
    read: async (image) => {
      const canvas = await draw(image)
      const size = { width: canvas.width, height: canvas.height }
      try {
        // Only the words with their boxes: no text, hOCR or TSV pages to build.
        const { data } = await worker.recognize(canvas, {}, { blocks: true, text: false, hocr: false, tsv: false })
        const words: PageWord[] = []
        let line = 0
        ;(data.paragraphs ?? []).forEach((p, paragraph) => {
          for (const l of p.lines) {
            for (const w of l.words) {
              const text = w.text.trim()
              if (text !== '') words.push({ text, box: w.bbox, line, paragraph })
            }
            line++
          }
        })
        return { words, size }
      } finally {
        // iOS counts a canvas's memory until it is collected: let it go now.
        canvas.width = 0
        canvas.height = 0
      }
    },
    close: async () => {
      await worker.terminate()
    },
  }
}

/** The page reader of the browser: tesseract.js (as the cover reader), loaded when first used. */
export async function browserPageReader(): Promise<PageReader> {
  const { createWorker } = await import('tesseract.js')
  return pageReaderWith(createWorker as unknown as CreateWorker)
}
