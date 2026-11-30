// The part of foliate-js's view.js the app uses (ours, not upstream's: see VENDORED.md).

export type TocItem = { label: string; href: string; subitems?: TocItem[] | null }

export type FoliateBook = {
  toc?: TocItem[] | null
  /** The book's pages, in order; `id` is the page's href (the name `transformTarget` gives its resource). */
  sections?: ({ id: string } | null)[]
  /** Fires `data` (detail: { data, type, name }) for each resource before it becomes a blob URL; `data` may be replaced. */
  transformTarget?: EventTarget
}

export type RelocateDetail = { fraction: number; cfi: string; tocItem?: { label?: string } | null }

export interface FoliateView extends HTMLElement {
  book: FoliateBook
  renderer: { setStyles?(css: string): void; next(): Promise<void>; prev(): Promise<void> }
  lastLocation: RelocateDetail | null
  open(book: FoliateBook | File): Promise<void>
  init(options: { lastLocation?: string | null; showTextStart?: boolean }): Promise<void>
  goTo(target: string | number): Promise<unknown>
  goToFraction(fraction: number): Promise<void>
  next(): Promise<void>
  prev(): Promise<void>
  addAnnotation(annotation: { value: string }, remove?: boolean): Promise<unknown>
  deleteAnnotation(annotation: { value: string }): Promise<unknown>
  getCFI(index: number, range: Range): string
  close(): void
}

export function makeBook(file: File): Promise<FoliateBook>

export class UnsupportedTypeError extends Error {}
export class NotFoundError extends Error {}
