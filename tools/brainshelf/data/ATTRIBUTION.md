# Data attribution

- **ConceptNet 5.7** — Speer, Chin, Havasi. "ConceptNet 5.5: An Open Multilingual Graph of General Knowledge." Licensed CC BY-SA 4.0. https://conceptnet.io — https://creativecommons.org/licenses/by-sa/4.0/
- **List of Dirty, Naughty, Obscene, and Otherwise Bad Words (LDNOOBW)** — licensed CC BY 4.0. https://github.com/LDNOOBW/List-of-Dirty-Naughty-Obscene-and-Otherwise-Bad-Words — https://creativecommons.org/licenses/by/4.0/ — copied as `data/blocked-words.txt`.
- **wordfreq** — Robyn Speer. Code Apache-2.0, data CC BY-SA 4.0. https://github.com/rspeer/wordfreq — used to build `data/common-words.txt`.
- **nsfw_model (GantMan)** — MobileNetV2 224 image classifier (drawings, hentai, neutral, porn, sexy) used for the on-device photo check. Licensed MIT, Copyright (c) 2020 The nsfw_model Developers. https://github.com/GantMan/nsfw_model — licence https://github.com/GantMan/nsfw_model/blob/master/LICENSE.md. Source: release 1.2.0 asset https://github.com/GantMan/nsfw_model/releases/download/1.2.0/mobilenet_v2_140_224.1.zip (SHA-256 `22c0892695929639c16ea302996b8f64df9c52e7a6c1d874c1de1047bfe109f7`). `androidApp/src/main/assets/nsfw.tflite` is that release's SavedModel converted to TFLite with float16 weights (SHA-256 `9e374a7bf9b244ee476da8f8f9f0d47f721aa28818b0233e57c77412b0e5ea4d`, 8.7 MB); see `tools/nsfw/README.md`.
- **Project Gutenberg** — Opening lines: public-domain texts, checked against Project Gutenberg editions. `data/books/first-lines.json` quotes the opening sentence of each book and names the ebook number it was checked against (https://www.gutenberg.org/ebooks/NUMBER), fetched from the mirror https://gutenberg.pglaf.org by `tools/books/check-first-lines.ts`. Book identifiers are Wikidata item ids (Wikidata, CC0 1.0, https://www.wikidata.org).
- **Wikidata** — Book titles, authors and years: Wikidata (CC0). `data/books/shelf.json` is built from Wikidata (CC0 1.0, https://www.wikidata.org) by `tools/books/build-shelf.ts`; `data/books/year-overrides.json` and `data/books/shelf-edits.json` hold our own year corrections, drops and title fixes from review.

`data/bridge/*` (`links.tsv.gz`, `words.txt`) is a derived work of ConceptNet and is shared under CC BY-SA 4.0. `data/common-words.txt` is a derived work of wordfreq's data and ConceptNet and is shared under CC BY-SA 4.0.

How they are built:

- `tools/conceptnet/build.ts` keeps English single words (3 to 12 letters) linked by selected relations with weight >= 1, drops words in `data/blocked-words.txt` (whole-word match) and words containing an entry of `data/strong-substrings.txt` (substring match), then repeatedly drops words with fewer than 8 links. The degree floor is 8, not the 5 first planned: 5 gave about 61,000 words, 12 about 11,000; 8 gives 25,076 words and 288,494 links.
- `tools/common-words.py` keeps wordfreq's top 20,000 English words that are in `data/bridge/words.txt`, with the same two filters: 10,414 words.
- `data/strong-substrings.txt` is our own short list of strong slurs and profanity that are never innocent inside another word. It also removes a few rare innocent words (for example niggard, retardation, shittah); that cost is accepted.
