# foliate-js (vendored)

- Source: https://github.com/johnfactotum/foliate-js
- Commit: `78914aef4466eb960965702401634c2cb348e9b1` (2026-05-01)
- Licence: MIT (`LICENSE`, kept as is)

## Files kept

The EPUB path only: `view.js`, `paginator.js`, `fixed-layout.js` (pre-paginated EPUBs), `epub.js`, `epubcfi.js`,
`overlayer.js`, `progress.js`, `text-walker.js`, `search.js` and `tts.js` (loaded by `view.js` only when used; the app
uses neither), and `vendor/zip.js`.

Not kept: the PDF (with `vendor/pdfjs`, 13 MB), MOBI, FB2 and comic-book loaders, `vendor/fflate.js`, the demo
(`reader.html`, `reader.js`, `ui/`) and the tests.

## Local changes

- `view.js`, `makeBook`: EPUB only (a zip or a directory); anything else throws `UnsupportedTypeError`. The format
  checks it no longer uses (`isPDF`, `isCBZ`, `isFB2`, `isFBZ`) are left in place, unused, so the file stays close to
  upstream.

## Security

foliate-js does not run an EPUB's scripts safely on its own (WebKit needs `allow-scripts` on the iframe). The app
cleans every page before it is shown (`src/ebooks/sanitize.ts`, attached to `book.transformTarget`'s `data` event in
`src/ebooks/view.ts`): scripts, `on*` handlers and `javascript:` links are removed, and each page carries a
Content-Security-Policy with no scripts and no network.

`view.d.ts` declares the part of `view.js` the app uses (it is ours, not upstream's).
