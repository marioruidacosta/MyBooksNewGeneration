import type { PageWord } from './pageText'

/** Reads the words of a photo of a page, each with its box in the picture it read (of [size]). */
export type PageReader = {
  read(image: Blob): Promise<{ words: PageWord[]; size: { width: number; height: number } }>
  close(): Promise<void>
}

/** A phone photo is large and slow to read; text of a page reads well at this size (the longer side, in pixels). */
const MAX_SIDE = 2000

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

/** The page reader of the browser: tesseract.js in Portuguese and English (as the cover reader), loaded when first used. */
export async function browserPageReader(): Promise<PageReader> {
  const { createWorker } = await import('tesseract.js')
  const worker = await createWorker(['por', 'eng'], 1)
  return {
    read: async (image) => {
      const canvas = await canvasOf(image)
      const { data } = await worker.recognize(canvas)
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
      return { words, size: { width: canvas.width, height: canvas.height } }
    },
    close: async () => {
      await worker.terminate()
    },
  }
}
