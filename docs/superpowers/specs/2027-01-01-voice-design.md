# Voice: a microphone in search and notes, and four spoken commands

Approved by the owner on 2027-01-01 from drawn mockups (phone and computer, every look).

## What the reader gets

- **A microphone in the search box.** Saying a title or an author searches, as typing does.
- **The same microphone understands four commands**, in English and Portuguese: the page reached, a book finished, a book
  to add (To read or To buy), and where a book is. A card shows the book and the change; nothing is written without a tap.
- **Notes, the review and quotes have their own microphone.** The words are added at the end of what is there.
- While it listens: examples, English or Português (the last choice is kept on the device), and Stop.
- It listens until Stop, or half a minute without words (which is said). In the search every phrase is a new search, its
  results shown under a line that says it listens; a command pauses listening until it is answered. Typing, opening a book
  and closing the search end it. Browsers and phones often end a stretch of speech with no words though there was
  speech; that alone never ends the listening.

## Rules

- What was heard stays in the search box and can be corrected; the corrected words are understood again.
- A title of the library always wins over a command that reads the same.
- No book named for the page or for finishing: the book being read, or a choice when there are several.
- A page past the book's last is refused; the last page asks to mark it as read.
- A book already in the library isn't added twice. "Another edition" shows the ordinary results.
- Every change offers Undo.
- Where a book is: lent (to whom), on its shelf, an ebook, not placed yet, or only in To buy.
- No microphone where the browser can't listen (Firefox), nor on iPhone's app for now.

## Approaches considered

- **Commands without AI (chosen):** patterns over the words heard. Free, private, works on any phone. Only known phrasings.
- **A language model:** freer phrasing, but paid, or only on the newest phones.
- **Google's own speech window on Android:** no microphone permission, but no examples or language switch in it.

## How

- Speech to text: the browser's `SpeechRecognition`; Android's `SpeechRecognizer`. Libravio never gets or keeps the sound.
  Both may send it to their maker, and the privacy page says so.
- `voice/phrases.json` lists phrases and what they mean. The website's and Android's understanding are both tested with it.
- The card takes the place of the search's results; no new page. No database change.
