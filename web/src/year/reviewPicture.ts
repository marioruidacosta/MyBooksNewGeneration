/**
 * Where a cover is read from for the picture, in turn: its own address, then (for a site that doesn't let pages read
 * its pictures, as Google Books) through the wsrv.nl image proxy, as the National Library's covers are kept.
 */
export function pictureSources(src: string): string[] {
  if (src.startsWith('blob:') || src.startsWith('data:')) return [src]
  return [src, `https://wsrv.nl/?url=${encodeURIComponent(src)}&output=jpg`]
}

/** [src] loaded so it can be drawn into a picture that is then read (shared), or null when no source allows that. */
async function readableImage(src: string): Promise<HTMLImageElement | null> {
  for (const source of pictureSources(src)) {
    const copy = new Image()
    if (!source.startsWith('blob:') && !source.startsWith('data:')) copy.crossOrigin = 'anonymous'
    copy.src = source
    try {
      await copy.decode()
      return copy
    } catch {
      // Not readable from here: the next source.
    }
  }
  return null
}

/**
 * The review card as a PNG, drawn from the card as it shows: each box's colour, each picture and each word where the
 * page put it. A cover no source lets pages read is left out (drawing it would make the whole picture unreadable to
 * the page, so it couldn't be shared).
 */
export async function cardPicture(card: HTMLElement, scale = 2): Promise<Blob> {
  const origin = card.getBoundingClientRect()
  const canvas = document.createElement('canvas')
  canvas.width = Math.ceil(origin.width * scale)
  canvas.height = Math.ceil(origin.height * scale)
  const g = canvas.getContext('2d')
  if (!g) throw new Error('this browser cannot draw pictures')
  g.scale(scale, scale)
  const at = (r: DOMRect) => ({ x: r.left - origin.left, y: r.top - origin.top, w: r.width, h: r.height })

  const elements = [card, ...card.querySelectorAll<HTMLElement>('*')]
  // Boxes first (the card, the bar), then pictures, then words on top.
  for (const el of elements) {
    const style = getComputedStyle(el)
    const fill = style.backgroundColor
    if (fill && fill !== 'transparent' && !/rgba\(.*,\s*0\)$/.test(fill)) {
      const { x, y, w, h } = at(el.getBoundingClientRect())
      g.fillStyle = fill
      g.beginPath()
      g.roundRect(x, y, w, h, Math.min(parseFloat(style.borderTopLeftRadius) || 0, h / 2))
      g.fill()
    }
    if (el.tagName === 'HR') {
      const { x, y, w } = at(el.getBoundingClientRect())
      g.fillStyle = style.borderTopColor
      g.fillRect(x, y, w, 1)
    }
  }
  await Promise.all(
    [...card.querySelectorAll('img')].map(async (img) => {
      const src = img.currentSrc || img.src
      if (!src) return
      const copy = await readableImage(src)
      if (!copy) return
      const { x, y, w, h } = at(img.getBoundingClientRect())
      const radius = parseFloat(getComputedStyle(img).borderTopLeftRadius) || 0
      // As object-fit: cover — the middle of the picture, filling the box.
      const fit = Math.max(w / copy.naturalWidth, h / copy.naturalHeight)
      const sw = w / fit
      const sh = h / fit
      g.save()
      g.beginPath()
      g.roundRect(x, y, w, h, radius)
      g.clip()
      g.drawImage(copy, (copy.naturalWidth - sw) / 2, (copy.naturalHeight - sh) / 2, sw, sh, x, y, w, h)
      g.restore()
    }),
  )
  const walker = document.createTreeWalker(card, NodeFilter.SHOW_TEXT)
  const range = document.createRange()
  for (let node = walker.nextNode(); node; node = walker.nextNode()) {
    const parent = node.parentElement
    if (!parent) continue
    // Hidden words aren't drawn (the stars are); a picture laid out off screen is hidden as a whole, which doesn't count.
    const hidden = parent.closest('[aria-hidden="true"]:not(.review-favourite__stars)')
    if (hidden && hidden !== card && card.contains(hidden)) continue
    const style = getComputedStyle(parent)
    // Lines cut off (two lines at most, or an ellipsis) end where their box does.
    const clip = parent.closest<HTMLElement>('.review-fact__value, .review-favourite__title, .review-picture__clip')?.getBoundingClientRect()
    g.font = `${style.fontStyle} ${style.fontWeight} ${style.fontSize} ${style.fontFamily}`
    g.fillStyle = style.color
    g.textBaseline = 'middle'
    // Word by word, so each line breaks where the page broke it.
    const text = node.textContent ?? ''
    for (const match of text.matchAll(/\S+/g)) {
      range.setStart(node, match.index)
      range.setEnd(node, match.index + match[0].length)
      const r = range.getBoundingClientRect()
      if (r.width === 0 || (clip && (r.bottom > clip.bottom + 1 || r.right > clip.right + 1))) continue
      const { x, y, h } = at(r)
      g.fillText(match[0], x, y + h / 2)
    }
  }
  return new Promise((resolve, reject) =>
    canvas.toBlob((blob) => (blob ? resolve(blob) : reject(new Error('the picture could not be made'))), 'image/png'),
  )
}
