import { Inflate } from 'fflate'
import { normalizeIsbn, type Found } from '../add/lookup'
import { blobBytes } from '../io/blobBytes'
import type { Book } from '../sync/model'
import { authorKey, findInLibrary } from '../text/keys'

/** What a file is: an EPUB that can be read (with what it says about itself), a protected one, or no EPUB. */
export type Inspected = { kind: 'epub'; found: Found } | { kind: 'adobe' | 'protected' | 'notEpub' }

/** Why a file isn't kept. */
export const EPUB_PROBLEMS: Record<'adobe' | 'protected' | 'notEpub', string> = {
  adobe: 'This book is protected with Adobe DRM. Read it in Adobe Digital Editions.',
  protected: "This file is protected and can't be opened.",
  notEpub: "That file isn't an EPUB.",
}

/** A part of the EPUB is read only when it unpacks to this at most: a hostile one can unpack to gigabytes. */
const PART_MAX = 2 * 1024 * 1024

/** Scrambled fonts (IDPF's and Adobe's way): a normal part of unprotected EPUBs. */
const FONT_OBFUSCATION = new Set(['http://www.idpf.org/2008/embedding', 'http://ns.adobe.com/pdf/enc#RC'])

/** A zip's directory is read only up to this: an EPUB's is far smaller. */
const DIRECTORY_MAX = 8 * 1024 * 1024

type Entry = { method: number; packed: number; unpacked: number; offset: number }

/** The zip's directory, by name; null when it isn't a whole zip (cut short, or no zip at all). */
async function zipEntries(file: File): Promise<Map<string, Entry> | null> {
  const tail = await blobBytes(file.slice(Math.max(0, file.size - 65_557)))
  const view = new DataView(tail.buffer, tail.byteOffset, tail.byteLength)
  // The end-of-directory record: its signature, searched from the end.
  let end = -1
  for (let i = tail.length - 22; i >= 0 && end < 0; i--) if (view.getUint32(i, true) === 0x06054b50) end = i
  if (end < 0) return null
  const size = view.getUint32(end + 12, true)
  const offset = view.getUint32(end + 16, true)
  if (offset + size > file.size || size > DIRECTORY_MAX) return null
  const dir = await blobBytes(file.slice(offset, offset + size))
  const d = new DataView(dir.buffer, dir.byteOffset, dir.byteLength)
  const decoder = new TextDecoder()
  const entries = new Map<string, Entry>()
  for (let at = 0; at + 46 <= dir.length && d.getUint32(at, true) === 0x02014b50; ) {
    const nameLength = d.getUint16(at + 28, true)
    entries.set(decoder.decode(dir.subarray(at + 46, at + 46 + nameLength)), {
      method: d.getUint16(at + 10, true), packed: d.getUint32(at + 20, true), unpacked: d.getUint32(at + 24, true), offset: d.getUint32(at + 42, true),
    })
    at += 46 + nameLength + d.getUint16(at + 30, true) + d.getUint16(at + 32, true)
  }
  return entries
}

/** [packed] unpacked; null when it comes to more than [PART_MAX], whatever its directory says. */
function unpack(packed: Uint8Array): Uint8Array | null {
  const parts: Uint8Array[] = []
  let total = 0
  const inflate = new Inflate((part) => {
    total += part.length
    if (total <= PART_MAX) parts.push(part)
  })
  // A little at a time, so a bomb stops early.
  for (let at = 0; at < packed.length && total <= PART_MAX; at += 4096) inflate.push(packed.subarray(at, at + 4096), at + 4096 >= packed.length)
  if (total > PART_MAX) return null
  const out = new Uint8Array(total)
  let at = 0
  for (const part of parts) {
    out.set(part, at)
    at += part.length
  }
  return out
}

/** An entry's text; null when there is none, or it can't or mustn't be unpacked. Throws when the file can't be read. */
async function entryText(file: File, entry: Entry | undefined): Promise<string | null> {
  if (!entry || entry.unpacked > PART_MAX || entry.packed > PART_MAX) return null
  // The entry's own header says where its data starts.
  const header = await blobBytes(file.slice(entry.offset, entry.offset + 30))
  if (header.length < 30) return null
  const h = new DataView(header.buffer, header.byteOffset, header.byteLength)
  if (h.getUint32(0, true) !== 0x04034b50) return null
  const start = entry.offset + 30 + h.getUint16(26, true) + h.getUint16(28, true)
  const data = await blobBytes(file.slice(start, start + entry.packed))
  try {
    const bytes = entry.method === 0 ? data : entry.method === 8 ? unpack(data) : null
    return bytes && new TextDecoder().decode(bytes)
  } catch {
    return null
  }
}

function xml(text: string | null): Document | null {
  if (text === null) return null
  const doc = new DOMParser().parseFromString(text, 'application/xml')
  return doc.getElementsByTagName('parsererror').length > 0 ? null : doc
}

/** Generational suffixes kept after a name ("Jr.", "III"); anything else after the given names is a title or dates. */
const NAME_SUFFIX = /^((jr|sr)\.?|[ivx]{1,4})$/i

/** "Queirós, Eça de" (as catalogues and many ebooks write names) as "Eça de Queirós" (the app's `personName`). */
export function personName(raw: string): string {
  const parts = raw.split(',').map((p) => p.trim()).filter((p) => p !== '')
  if (parts.length < 2) return parts[0] ?? ''
  return [parts[1], parts[0], ...parts.slice(2).filter((p) => NAME_SUFFIX.test(p))].join(' ')
}

/** A title from a file name: "Os_Maias.epub" gives "Os Maias" (the app's `titleFromFileName`). */
export function titleFromFileName(name: string): string {
  const base = name.slice(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1)
  const dot = base.lastIndexOf('.')
  const extension = dot < 0 ? '' : base.slice(dot + 1)
  return (extension.length >= 2 && extension.length <= 5 ? base.slice(0, dot) : base).replace(/_/g, ' ').replace(/\s+/g, ' ').trim()
}

/** The title, authors and ISBN of the package document, as far as it has them. */
function described(doc: Document | null, fileName: string): Found {
  const metadata = doc?.getElementsByTagNameNS('*', 'metadata')[0]
  const texts = (tag: string) =>
    [...(metadata?.getElementsByTagNameNS('*', tag) ?? [])].map((e) => (e.textContent ?? '').replace(/\s+/g, ' ').trim()).filter((t) => t !== '')
  const isbns = texts('identifier').map((id) => normalizeIsbn(id.slice(id.lastIndexOf(':') + 1).replace(/[^\dXx]/g, '')))
  return {
    isbn: isbns.find((i) => i !== null) ?? null,
    title: texts('title')[0] ?? (titleFromFileName(fileName) || 'Untitled'),
    authors: texts('creator').map(personName).filter((n) => n !== ''),
    publisher: null, year: null, pages: null, coverUrl: null, description: null,
  }
}

/** What an EPUB's encryption.xml protects (the app's `epubProtection`). */
function protection(encryption: string | null): 'adobe' | 'protected' | null {
  const algorithms = [...(encryption ?? '').matchAll(/Algorithm\s*=\s*["']([^"']+)["']/g)].map((m) => m[1].trim()).filter((a) => !FONT_OBFUSCATION.has(a))
  if (algorithms.length === 0) return null
  return algorithms.some((a) => a.includes('adobe.com')) ? 'adobe' : 'protected'
}

/**
 * What [file] is. An EPUB is a whole zip that holds META-INF/container.xml (a .docx, a comic or a download cut short is
 * not); only the small parts it describes itself with are read, and nothing is sent anywhere. Throws when the file can't
 * be read (not downloaded from iCloud yet, say).
 */
export async function inspectEpub(file: File): Promise<Inspected> {
  const entries = await zipEntries(file)
  if (!entries?.has('META-INF/container.xml')) return { kind: 'notEpub' }
  if (entries.has('META-INF/rights.xml')) return { kind: 'adobe' }
  const encryption = entries.get('META-INF/encryption.xml')
  const says = await entryText(file, encryption)
  // One that can't be read is taken for protection: the book may not open.
  const locked = encryption && says === null ? 'protected' : protection(says)
  if (locked) return { kind: locked }
  const container = xml(await entryText(file, entries.get('META-INF/container.xml')))
  const path = container?.getElementsByTagNameNS('*', 'rootfile')[0]?.getAttribute('full-path') ?? ''
  return { kind: 'epub', found: described(xml(await entryText(file, entries.get(path) ?? entries.get(decoded(path)))), file.name) }
}

function decoded(path: string): string {
  try {
    return decodeURIComponent(path)
  } catch {
    return path
  }
}

/** The library's copy of an ebook: the same ISBN, or the same title (before any subtitle) by the same first author. */
export function matchEbook(found: Found, books: Book[]): Book | undefined {
  const byIsbn = found.isbn === null ? undefined : books.find((b) => b.isbn === found.isbn)
  // Never by the title alone.
  if (byIsbn || authorKey(found.authors[0] ?? '') === '') return byIsbn
  return findInLibrary({ isbn: null, title: found.title, authors: found.authors.join(', ') }, books)
}
