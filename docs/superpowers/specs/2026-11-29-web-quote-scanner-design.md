# Quote scanner on the website: design

Approved by the user on 2026-11-29 (short design for a small change).

## Intent

The Android app makes a quote from a photo of a page (Quotes → From a photo: the whole page's text goes into the New
quote box, to be cut down). The website shows and edits quotes but can't make one from a photo. The user wants it on
the website (the iPhone app is the installed website), and chose a quicker way to get exactly the passage: mark it on
the photo.

## Goals

- On a book's page, Quotes gains **From a photo** beside the way to add a quote by hand.
- It opens the phone's own camera (`<input type="file" accept="image/*" capture="environment">`); on a computer, the
  same button picks an image file.
- The photo is read with tesseract.js in Portuguese and English (as the cover reader, `coverText` in
  `web/src/scan/camera.ts`), keeping each word's box.
- The photo is shown with its words; the reader taps the **first word**, then the **last word**, and the passage
  between them (in reading order) is highlighted. A third tap starts a new selection.
- Buttons: **Use this** (the marked passage), **Whole page** (all the text, as Android does), **Retake**.
- Use this / Whole page open the usual New quote box with the text tidied as on Android (lines broken by the page
  width joined, a word hyphenated across lines put back together, paragraphs kept: port `tidyPageText` from
  `shared/.../domain/Quote.kt`), cut to the quote length limit, and the page filled in from the book's reading
  progress. Both stay editable before saving.
- "No text found in the photo" when nothing is read; an error message when reading fails.

## Non-goals

- The photo is not kept or uploaded: it is used only to read the text.
- Android keeps its whole-page flow for now; marking on the photo comes to Android later, as its own change.
- No live-camera scanning of a passage (one still photo).

## Constraints

- Free only: tesseract.js and its language data, as the scanner uses today.
- Works on an iPhone in the installed website (Safari) and on a computer.
- The marked passage must be the text the reader sees highlighted: no words outside it, none missing inside it.

## Approaches

- **Mark it on the photo (chosen):** tap the first and last words; only that passage goes in the box. Quicker to get
  exactly the quote on a phone; more to build.
- **Whole page, then trim (as Android):** simplest, but cutting three lines out of a dense page in a text box on a
  phone is clumsy. Kept as the Whole page button.

## Left to the builder

- How the photo is scaled to fit the screen and how the word boxes follow it (zoom is welcome, not required).
- How a tap that lands between words picks the nearest word.
- Reading order across columns (a single column is the common case).
