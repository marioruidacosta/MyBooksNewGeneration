import type { CoverLine } from './coverGuess'

/** The frame on the camera: a share of the shown picture's width, and its width-to-height ratio. */
export type FrameShape = { widthFraction: number; aspect: number }

/** Wide and short for a barcode or a printed ISBN (the app's `ScanFrame.Isbn`). */
export const ISBN_FRAME: FrameShape = { widthFraction: 0.86, aspect: 3.9 }

/** Book-shaped, portrait, for a front cover (the app's `ScanFrame.Cover`). */
export const COVER_FRAME: FrameShape = { widthFraction: 0.62, aspect: 2 / 3 }

export type BarcodeReader = { read(canvas: HTMLCanvasElement): string | null }
export type TextReader = { read(canvas: HTMLCanvasElement): Promise<string>; close(): Promise<void> }
/** Reads a cover: its lines, top to bottom, with the height of their letters. */
export type CoverReader = { read(canvas: HTMLCanvasElement): Promise<CoverLine[]>; close(): Promise<void> }

/** What the scan page needs from the device; tests bring their own. */
export type ScanDevices = {
  start(video: HTMLVideoElement): Promise<MediaStream>
  stop(stream: MediaStream): void
  /** The frame's part of what the video shows now, scaled, in grey or not; null before the video plays. */
  grab(video: HTMLVideoElement, frame: FrameShape, scale: number, gray: boolean): HTMLCanvasElement | null
  barcode(): Promise<BarcodeReader>
  text(): Promise<TextReader>
  coverText(): Promise<CoverReader>
  /** The picture as a JPEG, for a cover photo. */
  photo(canvas: HTMLCanvasElement): Promise<Blob>
}

async function startCamera(video: HTMLVideoElement): Promise<MediaStream> {
  if (!navigator.mediaDevices?.getUserMedia) throw new Error('This browser has no camera access')
  const stream = await navigator.mediaDevices.getUserMedia({
    video: { facingMode: 'environment', width: { ideal: 1920 }, height: { ideal: 1080 } },
    audio: false,
  })
  // Safari plays a camera picture on its own only in a muted, inline video; set as attributes, not only properties.
  video.muted = true
  video.setAttribute('muted', '')
  video.setAttribute('playsinline', '')
  video.srcObject = stream
  // Refused without a tap on some phones: the page then offers "Start the camera" (video.paused stays true).
  await video.play().catch(() => {})
  return stream
}

const canvases = new Map<string, HTMLCanvasElement>()

function stopCamera(stream: MediaStream): void {
  stream.getTracks().forEach((t) => t.stop())
}

/**
 * The frame's part of the picture. The video is shown as "cover" in its box, so first the visible part of the picture
 * is worked out, then the frame inside it, centred.
 */
function grabFrame(video: HTMLVideoElement, frame: FrameShape, scale: number, gray: boolean): HTMLCanvasElement | null {
  const vw = video.videoWidth
  const vh = video.videoHeight
  const bw = video.clientWidth
  const bh = video.clientHeight
  // A paused video (not started yet, or refused) has nothing new to read.
  if (!vw || !vh || !bw || !bh || video.paused) return null
  const boxRatio = bw / bh
  let sx = 0
  let sy = 0
  let sw = vw
  let sh = vh
  if (vw / vh > boxRatio) {
    sw = vh * boxRatio
    sx = (vw - sw) / 2
  } else {
    sh = vw / boxRatio
    sy = (vh - sh) / 2
  }
  // As the frame is drawn: at most 90% of the height, keeping its shape.
  let cw = sw * frame.widthFraction
  let ch = cw / frame.aspect
  if (ch > sh * 0.9) {
    ch = sh * 0.9
    cw = ch * frame.aspect
  }
  // One canvas per kind of grab, used again each time: a new one several times a second runs the iPhone out of canvas
  // memory, and then nothing is read.
  const kind = `${frame.widthFraction}:${frame.aspect}:${scale}:${gray}`
  let canvas = canvases.get(kind)
  if (!canvas) {
    canvas = document.createElement('canvas')
    canvases.set(kind, canvas)
  }
  const width = Math.round(cw * scale)
  const height = Math.round(ch * scale)
  if (canvas.width !== width) canvas.width = width
  if (canvas.height !== height) canvas.height = height
  const g = canvas.getContext('2d', { willReadFrequently: true })
  if (!g) return null
  g.filter = gray ? 'grayscale(1) contrast(1.6)' : 'none'
  g.drawImage(video, sx + (sw - cw) / 2, sy + (sh - ch) / 2, cw, ch, 0, 0, canvas.width, canvas.height)
  return canvas
}

/** The real camera and readers; the libraries load only now, when the scanner opens. */
export const browserDevices: ScanDevices = {
  start: startCamera,
  stop: stopCamera,
  grab: grabFrame,
  barcode: async () => {
    const z = await import('@zxing/library')
    const hints = new Map()
    hints.set(z.DecodeHintType.POSSIBLE_FORMATS, [z.BarcodeFormat.EAN_13])
    hints.set(z.DecodeHintType.TRY_HARDER, true)
    const reader = new z.MultiFormatReader()
    reader.setHints(hints)
    return {
      read: (canvas) => {
        try {
          const bitmap = new z.BinaryBitmap(new z.HybridBinarizer(new z.HTMLCanvasElementLuminanceSource(canvas)))
          return reader.decode(bitmap).getText()
        } catch {
          return null
        } finally {
          reader.reset()
        }
      },
    }
  },
  text: async () => {
    const { createWorker } = await import('tesseract.js')
    const worker = await createWorker('eng', 1)
    await worker.setParameters({ tessedit_char_whitelist: '0123456789X-ISBN ', tessedit_pageseg_mode: '6' as never })
    return {
      read: async (canvas) => (await worker.recognize(canvas)).data.text ?? '',
      close: async () => {
        await worker.terminate()
      },
    }
  },
  coverText: async () => {
    const { createWorker } = await import('tesseract.js')
    // Covers are in English and Portuguese, in any letters: no whitelist.
    const worker = await createWorker(['eng', 'por'], 1)
    return {
      read: async (canvas) =>
        ((await worker.recognize(canvas)).data.lines ?? [])
          .map((l) => ({ text: l.text.trim(), height: l.bbox.y1 - l.bbox.y0, top: l.bbox.y0 }))
          .sort((a, b) => a.top - b.top)
          .map(({ text, height }) => ({ text, height })),
      close: async () => {
        await worker.terminate()
      },
    }
  },
  photo: (canvas) =>
    new Promise((resolve, reject) =>
      canvas.toBlob((b) => (b ? resolve(b) : reject(new Error("Couldn't take the photo. Try again."))), 'image/jpeg', 0.9),
    ),
}
