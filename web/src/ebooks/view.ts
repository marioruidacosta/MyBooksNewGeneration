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
  // Highlights drawn as a translucent yellow marker.
  view.addEventListener('draw-annotation', (e) => {
    const { draw } = (e as CustomEvent<{ draw: (f: unknown, o: object) => void }>).detail
    draw(Overlayer.highlight, { color: 'rgb(255 200 0 / 0.45)' })
  })
  return {
    async open(file, at) {
      const book = await makeBook(file)
      book.transformTarget?.addEventListener('data', (e) => {
        const detail = (e as CustomEvent<{ data: unknown; type: string }>).detail
        detail.data = Promise.resolve(detail.data).then((d) => (typeof d === 'string' ? sanitizeSection(d, detail.type) : d))
      })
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
    onTapMark(fn) {
      view.addEventListener('show-annotation', (e) => fn((e as CustomEvent<{ value: string }>).detail.value))
    },
    close() {
      view.close()
      view.remove()
    },
  }
}
