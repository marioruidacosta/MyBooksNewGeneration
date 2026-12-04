import { coverColorCss } from '../covers/coverColor'
import type { CoverSource } from '../covers/storage'
import type { QuoteItem } from './allQuotes'
import { pictureCover } from './pictureCover'
import { layoutPicture, PICTURE, type PictureFont } from './pictureLayout'
import { APP_NAME } from '../appName'

const SERIF = "'Literata Variable', Literata, Georgia, serif"
const SANS = "system-ui, -apple-system, 'Segoe UI', Roboto, 'Helvetica Neue', Arial, sans-serif"
const PAPER = '#fbf7f0'
const INK = '#1e1b16'
const INK_SOFT = '#4e473d'
const MARK = '#80776b'
const ON_CLOTH = '#f7f1e6'

const fontOf = (font: PictureFont, size: number): string =>
  font === 'quote' ? `${String(size)}px ${SERIF}` : font === 'title' ? `italic 700 ${String(size)}px ${SERIF}` : `${String(size)}px ${SANS}`

/** Literata is the site's own font: drawn before it has loaded, the picture would be in Georgia. */
async function fontsReady(): Promise<void> {
  try {
    await Promise.all([document.fonts.load(`54px ${SERIF}`), document.fonts.load(`italic 700 38px ${SERIF}`)])
  } catch {
    // Drawn in the fallback serif.
  }
}

/** The cover, cut to the frame's shape (as `object-fit: cover`), with a small shadow. */
function drawCover(ctx: CanvasRenderingContext2D, cover: ImageBitmap, x: number, y: number, w: number, h: number) {
  const scale = Math.max(w / cover.width, h / cover.height)
  const sw = w / scale
  const sh = h / scale
  ctx.save()
  ctx.shadowColor = 'rgb(0 0 0 / 0.35)'
  ctx.shadowBlur = 12
  ctx.shadowOffsetY = 4
  ctx.drawImage(cover, (cover.width - sw) / 2, (cover.height - sh) / 2, sw, sh, x, y, w, h)
  ctx.restore()
}

/** The generated cover: the title's cloth colour with the title on it. */
function drawGenerated(ctx: CanvasRenderingContext2D, title: string, x: number, y: number, w: number, h: number) {
  ctx.save()
  ctx.shadowColor = 'rgb(0 0 0 / 0.35)'
  ctx.shadowBlur = 12
  ctx.shadowOffsetY = 4
  ctx.fillStyle = coverColorCss(title)
  ctx.fillRect(x, y, w, h)
  ctx.restore()
  ctx.fillStyle = ON_CLOTH
  ctx.font = `20px ${SERIF}`
  ctx.textBaseline = 'top'
  const lines: string[] = []
  let line = ''
  for (const word of title.split(/\s+/)) {
    const next = line === '' ? word : `${line} ${word}`
    if (line !== '' && ctx.measureText(next).width > w - 16) {
      lines.push(line)
      line = word
    } else line = next
  }
  lines.push(line)
  lines.slice(0, 7).forEach((l, i) => ctx.fillText(l, x + 8, y + 10 + i * 24, w - 16))
}

/** A quote's picture, as a PNG: paper, the book's cloth band, the quote, the cover and the credit, a small mark. */
export async function drawPicture(item: QuoteItem, cover: ImageBitmap | null): Promise<Blob> {
  await fontsReady()
  const P = PICTURE
  const canvas = document.createElement('canvas')
  const ctx = canvas.getContext('2d')
  if (!ctx) throw new Error("This browser can't draw the picture")
  const measure = (text: string, font: PictureFont, size: number) => {
    ctx.font = fontOf(font, size)
    return ctx.measureText(text).width
  }
  const { quote, book } = item
  const layout = layoutPicture(quote.text, book.title, book.authors, quote.page, measure)
  canvas.width = layout.width
  canvas.height = layout.height

  ctx.fillStyle = PAPER
  ctx.fillRect(0, 0, layout.width, layout.height)
  ctx.fillStyle = coverColorCss(book.title)
  ctx.fillRect(0, 0, layout.width, P.band)

  ctx.textBaseline = 'top'
  ctx.textAlign = 'left'
  ctx.fillStyle = INK
  ctx.font = fontOf('quote', layout.quoteSize)
  const quoteLine = layout.quoteSize * P.quoteLineHeight
  const half = (quoteLine - layout.quoteSize) / 2
  layout.quoteLines.forEach((line, i) => ctx.fillText(line, P.marginX, layout.top + i * quoteLine + half))

  const row = layout.top + layout.quoteLines.length * quoteLine + P.gap
  if (cover) drawCover(ctx, cover, P.marginX, row, P.coverWidth, P.coverHeight)
  else drawGenerated(ctx, book.title, P.marginX, row, P.coverWidth, P.coverHeight)

  const titleLine = P.titleSize * P.creditLineHeight
  const authorLine = P.authorSize * P.creditLineHeight
  const textHeight = layout.titleLines.length * titleLine + P.creditGap + layout.authorLines.length * authorLine
  const textX = P.marginX + P.coverWidth + P.coverGap
  let y = row + Math.max(0, (P.coverHeight - textHeight) / 2)
  ctx.fillStyle = INK
  ctx.font = fontOf('title', P.titleSize)
  for (const line of layout.titleLines) {
    ctx.fillText(line, textX, y + (titleLine - P.titleSize) / 2)
    y += titleLine
  }
  y += P.creditGap
  ctx.fillStyle = INK_SOFT
  ctx.font = fontOf('author', P.authorSize)
  for (const line of layout.authorLines) {
    ctx.fillText(line, textX, y + (authorLine - P.authorSize) / 2)
    y += authorLine
  }

  ctx.fillStyle = MARK
  ctx.font = `600 ${String(P.markSize)}px ${SANS}`
  ctx.textAlign = 'right'
  ctx.textBaseline = 'alphabetic'
  ctx.fillText(APP_NAME, layout.width - P.markInset, layout.height - P.markInset)

  return new Promise((resolve, reject) =>
    canvas.toBlob((blob) => {
      // iPhones cap the memory all canvases may hold: let this one go at once.
      canvas.width = 0
      canvas.height = 0
      if (blob) resolve(blob)
      else reject(new Error("The picture couldn't be made"))
    }, 'image/png'),
  )
}

/** A quote's picture with its book's cover (or the generated one, when the cover can't be had). */
export async function quotePicture(item: QuoteItem, source: CoverSource | null, stamp: number): Promise<Blob> {
  const cover = await pictureCover(item.book, source, stamp)
  try {
    return await drawPicture(item, cover)
  } finally {
    cover?.close()
  }
}
