import { strToU8, zipSync } from 'fflate'
import { describe, expect, it, vi } from 'vitest'
import type { Found } from '../add/lookup'
import type { Book } from '../sync/model'
import { inspectEpub, matchEbook, personName, titleFromFileName } from './epubFile'
import { minimalEpub, testEpub, testZip } from './testZip'

const file = (bytes: Uint8Array<ArrayBuffer> | string, name = 'os_maias.epub') => new File([bytes], name)
const opf = (metadata: string) =>
  `<?xml version="1.0" encoding="UTF-8"?><package xmlns="http://www.idpf.org/2007/opf" version="3.0"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:opf="http://www.idpf.org/2007/opf">${metadata}</metadata><manifest/></package>`
const MAIAS = opf(
  '<dc:identifier>urn:uuid:9a1c</dc:identifier><dc:identifier id="id">urn:isbn:9789722039994</dc:identifier><dc:title>Os Maias</dc:title><dc:title>Episódios</dc:title><dc:creator opf:file-as="Queirós, Eça de">Eça de Queirós</dc:creator><dc:language>pt</dc:language>',
)
const found = async (f: File): Promise<Found> => {
  const i = await inspectEpub(f)
  if (i.kind !== 'epub') throw new Error(i.kind)
  return i.found
}
const kind = async (f: File) => (await inspectEpub(f)).kind

describe('what an EPUB says about itself', () => {
  it('titleAuthorsAndIsbnAreRead', async () => {
    expect(await found(file(testEpub(MAIAS)))).toEqual({
      isbn: '9789722039994', title: 'Os Maias', authors: ['Eça de Queirós'], publisher: null, year: null, pages: null,
      coverUrl: null, description: null,
    })
  })

  it('anIsbn10BecomesThirteenDigitsAndOtherIdentifiersAreSkipped', async () => {
    const f = await found(file(testEpub(opf('<dc:identifier>calibre:1234</dc:identifier><dc:identifier>0-441-01359-7</dc:identifier><dc:title>Dune</dc:title>'))))
    expect(f.isbn).toBe('9780441013593')
    expect((await found(file(testEpub(opf('<dc:identifier>urn:uuid:1</dc:identifier><dc:title>Dune</dc:title>'))))).isbn).toBeNull()
  })

  it('severalAuthorsAndCatalogueNames', async () => {
    const f = await found(file(testEpub(opf('<dc:title>X</dc:title><dc:creator>Queirós, Eça de</dc:creator><dc:creator> Ana  </dc:creator><dc:creator> </dc:creator>'))))
    expect(f.authors).toEqual(['Eça de Queirós', 'Ana'])
  })

  it('entitiesAndSpacesAreText', async () => {
    const f = await found(file(testEpub(opf('<dc:title>\n  Crime &amp; Castigo  </dc:title><dc:creator>A &lt;B&gt;</dc:creator>'))))
    expect(f).toMatchObject({ title: 'Crime & Castigo', authors: ['A <B>'] })
  })

  it('anOlderEpubsNestedMetadataIsRead', async () => {
    const old = opf('<dc-metadata><dc:Title>No</dc:Title><dc:title>Velho</dc:title></dc-metadata>')
    expect((await found(file(testEpub(old)))).title).toBe('Velho')
  })

  it('aCompressedEpubIsReadWherePackageDocumentsAre', async () => {
    const at = (path: string, opfName = path) => zipSync({
      mimetype: [strToU8('application/epub+zip'), { level: 0 }],
      'META-INF/container.xml': strToU8(`<container xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="${path}" media-type="application/oebps-package+xml"/></rootfiles></container>`),
      [opfName]: [strToU8(MAIAS.replace('</package>', `${' '.repeat(5000)}</package>`)), { level: 9 }],
    }) as Uint8Array<ArrayBuffer>
    expect((await found(file(at('content.opf')))).title).toBe('Os Maias')
    expect((await found(file(at('OEBPS/deep/package.opf')))).title).toBe('Os Maias')
    expect((await found(file(at('OEBPS/my%20book.opf', 'OEBPS/my book.opf')))).title).toBe('Os Maias')
  })

  it('withNoTitleTheFileNameIsIt', async () => {
    expect((await found(file(testEpub(opf('<dc:creator>Eça</dc:creator>'))))).title).toBe('os maias')
    expect((await found(file(testEpub(opf('<dc:title> </dc:title>')), '.epub'))).title).toBe('Untitled')
    // No package document, or one that isn't XML: still an EPUB.
    expect((await found(file(minimalEpub()))).title).toBe('os maias')
    expect(await found(file(testEpub('<package><metadata><dc:title>broken')))).toMatchObject({ title: 'os maias', authors: [], isbn: null })
  })

  it('adobesProtectionIsToldApart', async () => {
    const encryption = (algorithm: string) => `<encryption><EncryptedData><EncryptionMethod Algorithm="${algorithm}"/></EncryptedData></encryption>`
    const with_ = (name: string, text: string) => file(testEpub(MAIAS, [[name, text]]))
    expect(await kind(with_('META-INF/rights.xml', '<rights/>'))).toBe('adobe')
    expect(await kind(with_('META-INF/encryption.xml', encryption('http://ns.adobe.com/adept')))).toBe('adobe')
    expect(await kind(with_('META-INF/encryption.xml', encryption('http://www.w3.org/2001/04/xmlenc#aes256-cbc')))).toBe('protected')
    // Fonts scrambled: a normal part of unprotected books.
    for (const fonts of ['http://www.idpf.org/2008/embedding', 'http://ns.adobe.com/pdf/enc#RC']) {
      expect(await kind(with_('META-INF/encryption.xml', encryption(fonts)))).toBe('epub')
    }
  })

  it('aProtectionThatCantBeReadIsProtection', async () => {
    // Over what is read, or broken: not taken for an unprotected book.
    const big = `<encryption>${' '.repeat(2 * 1024 * 1024)}</encryption>`
    expect(await kind(file(testEpub(MAIAS, [['META-INF/encryption.xml', big]])))).toBe('protected')
  })

  it('aFileThatCantBeReadIsNotCalledSomethingElse', async () => {
    // Not downloaded from iCloud yet, or no longer allowed.
    vi.spyOn(FileReader.prototype, 'readAsArrayBuffer').mockImplementation(function (this: FileReader) {
      setTimeout(() => this.onerror?.(new ProgressEvent('error') as ProgressEvent<FileReader>))
    })
    await expect(inspectEpub(file(testEpub(MAIAS)))).rejects.toThrow('Could not read the file.')
    vi.restoreAllMocks()
  })

  it('aHugeDirectoryIsNotRead', async () => {
    const read = vi.spyOn(FileReader.prototype, 'readAsArrayBuffer')
    const zip = testEpub(MAIAS)
    // The same zip after 20 MB, whose end record says all of it is the directory.
    const bytes = new Uint8Array(20 * 1024 * 1024 + zip.length)
    bytes.set(zip, 20 * 1024 * 1024)
    const end = new DataView(bytes.buffer, bytes.length - 22)
    end.setUint32(12, bytes.length - 100, true)
    end.setUint32(16, 0, true)
    expect(await kind(file(bytes))).toBe('notEpub')
    expect(read.mock.calls.every(([blob]) => blob.size < 1024 * 1024)).toBe(true)
    read.mockRestore()
  })

  it('whatIsNoEpubSaysSo', async () => {
    expect(await kind(file('%PDF-1.7 not a zip'))).toBe('notEpub')
    expect(await kind(file(''))).toBe('notEpub')
    expect(await kind(file(testEpub(MAIAS).slice(0, 200)))).toBe('notEpub')
    expect(await kind(file(testZip([['word/document.xml', '<w/>']])))).toBe('notEpub')
  })

  it('aPartThatUnpacksToTooMuchIsNotRead', async () => {
    // Says it unpacks to 3 GB (its directory entry), or really unpacks to more than is read.
    const claims = testEpub(MAIAS)
    const view = new DataView(claims.buffer)
    for (let i = 0; i + 46 < claims.length; i++) {
      if (view.getUint32(i, true) !== 0x02014b50) continue
      const name = new TextDecoder().decode(claims.subarray(i + 46, i + 46 + view.getUint16(i + 28, true)))
      if (name.endsWith('.opf')) view.setUint32(i + 24, 3_000_000_000, true)
    }
    expect((await found(file(claims))).title).toBe('os maias')
    const bomb = zipSync({
      'META-INF/container.xml': strToU8('<container><rootfiles><rootfile full-path="a.opf"/></rootfiles></container>'),
      'a.opf': [new Uint8Array(40 * 1024 * 1024), { level: 9 }],
    }) as Uint8Array<ArrayBuffer>
    const lying = new DataView(bomb.buffer)
    for (let i = 0; i + 46 < bomb.length; i++) {
      if (lying.getUint32(i, true) === 0x02014b50 && lying.getUint32(i + 24, true) > 1e6) lying.setUint32(i + 24, 1000, true)
    }
    expect((await found(file(bomb))).title).toBe('os maias')
  }, 20_000)
})

describe('names', () => {
  it('cataloguedNamesAreTurnedRound', () => {
    expect(personName('Queirós, Eça de')).toBe('Eça de Queirós')
    expect(personName('King, Martin Luther, Jr.')).toBe('Martin Luther King Jr.')
    expect(personName('Tolstoy, Leo, graf')).toBe('Leo Tolstoy')
    expect(personName(' José Saramago ')).toBe('José Saramago')
    expect(personName(' , ')).toBe('')
  })

  it('aTitleFromAFileName', () => {
    expect(titleFromFileName('Os_Maias.epub')).toBe('Os Maias')
    expect(titleFromFileName('Vol. 2  da saga.epub')).toBe('Vol. 2 da saga')
    expect(titleFromFileName('sem extensao')).toBe('sem extensao')
  })
})

describe('the library’s copy of an ebook', () => {
  const book = (over: Partial<Book>) => ({ id: 'b', isbn: null, title: 'Os Maias', authors: 'Eça de Queirós', ...over }) as Book
  const of = (over: Partial<Found>): Found => ({
    isbn: null, title: 'Os Maias', authors: ['Eça de Queirós'], publisher: null, year: null, pages: null, coverUrl: null, description: null, ...over,
  })

  it('isFoundByIsbnOrByTitleAndFirstAuthor', () => {
    expect(matchEbook(of({ isbn: '9789722039994', title: 'Other', authors: [] }), [book({ isbn: '9789722039994' })])?.id).toBe('b')
    expect(matchEbook(of({ title: 'Os Maias: episódios' }), [book({})])?.id).toBe('b')
    expect(matchEbook(of({ authors: ['Queirós Eça de', 'Ana'] }), [book({})])?.id).toBe('b')
    expect(matchEbook(of({ authors: ['Ana'] }), [book({})])).toBeUndefined()
  })

  it('isNotFoundByTitleAlone', () => {
    expect(matchEbook(of({ authors: [] }), [book({ authors: '' })])).toBeUndefined()
  })
})
