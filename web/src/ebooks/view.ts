import type { FoliateView, TocItem } from '../vendor/foliate-js/view.js'
import { sanitizeSection } from './sanitize'

/** Where the reader is: a place to come back to, how far through the book, and the chapter's title when known. */
export type Relocation = { cfi: string; fraction: number; chapter: string | null }
export type ReaderLook = { size: number; colors: 'light' | 'sepia' | 'dark' }

/** What the reader page needs of an ebook view: foliate-js in the app, a fake in tests. */
export type EbookView = {
  /** Opens [file] at [at] (a place from [onRelocate]), or where the text starts. */
  open(file: File, at: string | null): Promise<void>
  next(): Promise<void>
  prev(): Promise<void>
  goTo(target: string): Promise<void>
  toc(): { label: string; href: string }[]
  setLook(look: ReaderLook): void
  onRelocate(fn: (r: Relocation) => void): void
  /** The text selected on the page and its place, or null when nothing is. */
  onSelect(fn: (s: { text: string; cfi: string } | null) => void): void
  /** Shows a highlight at [cfi]. */
  mark(cfi: string): Promise<void>
  unmark(cfi: string): Promise<void>
  /** A tap on a highlight. */
  onTapMark(fn: (cfi: string) => void): void
  /** A tap on the page (not a link, not while text is selected), at [x]: 0 the left edge, 1 the right. */
  onTap(fn: (x: number) => void): void
  close(): void
}

/** Page colours: paper and ink. */
export const PAGE_COLORS: Record<ReaderLook['colors'], { paper: string; ink: string }> = {
  light: { paper: '#fbf7f0', ink: '#1e1b16' },
  sepia: { paper: '#f3e9d2', ink: '#3a2a1c' },
  dark: { paper: '#16130f', ink: '#eae1d6' },
}

/** A book's contents as one list, in order; foliate-js gives null where there is no list. */
export const flattenToc = (items: TocItem[] | null | undefined): { label: string; href: string }[] =>
  (items ?? []).flatMap((i) => [{ label: (i.label ?? '').trim(), href: i.href }, ...flattenToc(i.subitems)])

/** Types a book may bring as they are (pictures, fonts, sound): nothing in them runs. */
const PASSIVE = /^(image\/(?!svg)[a-z0-9.+-]+|font\/[a-z0-9.+-]+|audio\/[a-z0-9.+-]+|video\/[a-z0-9.+-]+|application\/(font-[a-z0-9.+-]+|x-font-[a-z0-9.+-]+|vnd\.ms-opentype))$/

/**
 * A resource of the book as it may be shown. Text foliate parsed (pages, CSS, SVG) is cleaned ([sanitizeSection]); an
 * SVG that is a [page] becomes a locked XHTML page. Anything else comes as a Blob and is kept only if it is a picture, a
 * font or sound: a page of an odd type (`application/xml`, `text/html;charset=…`) is blanked, not served raw.
 */
export async function cleanResource(data: unknown, rawType: string, page: boolean): Promise<{ data: unknown; type: string }> {
  const type = (rawType ?? '').toLowerCase().split(';')[0].trim()
  const d = await data
  if (typeof d === 'string') {
    const svgPage = page && type === 'image/svg+xml'
    return { data: sanitizeSection(d, type, { page }), type: svgPage ? 'application/xhtml+xml' : type }
  }
  return PASSIVE.test(type) ? { data: d, type } : { data: '', type: 'text/plain' }
}

/** What foliate's loader hands over for each resource, before it becomes a blob: URL (it awaits `data` and `type`). */
export type ResourceDetail = { data: unknown; type: unknown; readonly name: string }

/** Replaces [detail]'s data and type with the cleaned ones ([cleanResource]); [pages] are the book's pages. */
export function cleanOnLoad(detail: ResourceDetail, pages: Set<string>): void {
  // Read before they are replaced: the cleaned data must not wait on itself.
  const { data, type } = detail
  const cleaned = Promise.resolve(type).then((t) => cleanResource(data, String(t), pages.has(detail.name)))
  detail.data = cleaned.then((c) => c.data)
  detail.type = cleaned.then((c) => c.type)
}

/**
 * A link out of the book: opened in a new window that can't reach back into the app, and only to http(s) or mailto;
 * foliate's own opening (with a way back) is stopped.
 */
export function openExternal(e: Event): void {
  e.preventDefault()
  const href = (e as CustomEvent<{ href: string }>).detail.href
  if (/^(https?:|mailto:)/i.test(href.trim())) window.open(href, '_blank', 'noopener,noreferrer')
}

/**
 * foliate-js in [host]. Every page of the book is cleaned before it is shown ([sanitizeSection]): the cleaner is
 * attached to the book before the view opens it, so no page is ever shown as the file has it.
 */
export async function foliateView(host: HTMLElement): Promise<EbookView> {
  const [{ makeBook }, { Overlayer }] = await Promise.all([
    import('../vendor/foliate-js/view.js'),
    import('../vendor/foliate-js/overlayer.js'),
  ])
  const view = document.createElement('foliate-view') as FoliateView
  view.style.display = 'block'
  view.style.width = '100%'
  view.style.height = '100%'
  host.append(view)
  view.addEventListener('external-link', openExternal)
  // Highlights drawn as a translucent yellow marker.
  view.addEventListener('draw-annotation', (e) => {
    const { draw } = (e as CustomEvent<{ draw: (f: unknown, o: object) => void }>).detail
    draw(Overlayer.highlight, { color: 'rgb(255 200 0 / 0.45)' })
  })
  return {
    async open(file, at) {
      const book = await makeBook(file)
      // The book's pages (an SVG among them is a page, not a picture).
      const pages = new Set((book.sections ?? []).flatMap((section) => (section ? [section.id] : [])))
      book.transformTarget?.addEventListener('data', (e) => cleanOnLoad((e as CustomEvent<ResourceDetail>).detail, pages))
      await view.open(book)
      await view.init({ lastLocation: at, showTextStart: true })
    },
    next: () => view.next(),
    prev: () => view.prev(),
    goTo: async (target) => {
      await view.goTo(target)
    },
    toc: () => flattenToc(view.book.toc),
    setLook({ size, colors }) {
      const { paper, ink } = PAGE_COLORS[colors]
      host.style.background = paper
      view.renderer.setStyles?.(
        `html, body { background: ${paper} !important; color: ${ink} !important; }
         html { font-size: ${String(size)}% !important; color-scheme: ${colors === 'dark' ? 'dark' : 'light'}; }
         a { color: inherit !important; }`,
      )
    },
    onRelocate(fn) {
      view.addEventListener('relocate', (e) => {
        const d = (e as CustomEvent<{ cfi: string; fraction: number; tocItem?: { label?: string } | null }>).detail
        fn({ cfi: d.cfi, fraction: d.fraction, chapter: d.tocItem?.label?.trim() || null })
      })
    },
    onSelect(fn) {
      view.addEventListener('load', (e) => {
        const { doc, index } = (e as CustomEvent<{ doc: Document; index: number }>).detail
        doc.addEventListener('selectionchange', () => {
          const selection = doc.getSelection()
          if (!selection || selection.isCollapsed || selection.rangeCount === 0) return fn(null)
          fn({ text: selection.toString(), cfi: view.getCFI(index, selection.getRangeAt(0)) })
        })
      })
    },
    mark: async (cfi) => {
      await view.addAnnotation({ value: cfi })
    },
    unmark: async (cfi) => {
      await view.deleteAnnotation({ value: cfi })
    },
    onTap(fn) {
      view.addEventListener('load', (e) => {
        const { doc } = (e as CustomEvent<{ doc: Document }>).detail
        doc.addEventListener('click', (click) => {
          const selection = doc.getSelection()
          if (selection && !selection.isCollapsed) return
          if ((click.target as Element | null)?.closest?.('a, area')) return
          // Where the tap was on the reader (the page's frame may be wider than the screen, scrolled into columns).
          const frame = doc.defaultView?.frameElement?.getBoundingClientRect()
          const box = host.getBoundingClientRect()
          if (!frame || box.width === 0) return
          fn((frame.left + click.clientX - box.left) / box.width)
        })
      })
    },
    onTapMark(fn) {
      view.addEventListener('show-annotation', (e) => fn((e as CustomEvent<{ value: string }>).detail.value))
    },
    close() {
      view.close()
      view.remove()
    },
  }
}
