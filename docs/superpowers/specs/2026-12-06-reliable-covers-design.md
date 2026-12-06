# Reliable covers — design

Date: 2026-12-06. Status: for approval.

## Why

Covers in **New books** come and go, on Android more than on the web. Library books whose cover came from the
National Library (BN) do the same. The covers exist (BN has one for 73 of December's 76 books), but BN serves them
badly:

- `https://rnod.bnportugal.gov.pt/...` fails (502 or timeout). Android loads exactly that address.
- `http://` works, but browsers and Android block plain http on an https app. The web goes through the wsrv.nl
  image proxy, which fails whenever BN is slow.
- Open Library and Google Books have almost none of these new Portuguese books (0 of 13 and 0 of 6 sampled).
- 94 of the 345 library books (27%) point at a BN link.

Goal: a cover that BN has is fetched **once**, by something that can retry, and then served from a reliable place.

## Goals

1. New books (list and book page, both apps) show the BN cover from GitHub Pages, next to the lists.
2. A book added to the library with a BN cover keeps its own copy (stored like a photo the reader took).
3. Library books that already point at BN get their own copy, once.
4. Same behaviour on Android and the web.

## Non-goals

- Google Books and Open Library links stay links (they are stable).
- No search for covers of books that have none anywhere.
- No change to photos readers took themselves.

## Anti-goals

- No weakening of the apps' transport security: no cleartext-traffic exception on Android, no http images on the web.
- No paid service.
- Never replace or lose a reader's own photo: only link covers on the hosts named below are touched.

## Approaches considered

| | Approach | Trade-off |
|---|---|---|
| A | Android also goes through wsrv.nl, as the web does | Smallest change, but every view still depends on BN being up at that moment, through a third party. Inconsistent stays. |
| **B (chosen)** | The nightly job downloads each BN cover once and publishes it on GitHub Pages; library books keep their own copy | Fixes the cause; covers load fast and offline-cached. Costs about 1–2 MB a month in the data branch. |
| C | A Supabase function as a cover proxy | Same view-time dependency on BN as A, plus function quota. |

## Design

### 1. Releases job (`releases/`, publishes from the `MyBooks` repo)

- For each listed book with a BN cover (`856$u` under `/ImagesBN/`), download it, check it is an image, scale it to
  480 px wide JPEG (JDK `ImageIO`, no new dependency) and write `releases/covers/<book id>.jpg` in the data dir.
- In the month JSON, `cover` becomes the published address
  `https://marioruidacosta.github.io/MyBooks/releases/covers/<book id>.jpg`. A new field `bnCover` keeps the BN address.
- A failed download leaves `cover` null and `bnCover` set. Each run retries such books in the kept months (at most 100
  a run, 2 s apart, like the OAI requests).
- When a month drops out (7 kept), its covers are deleted with it.
- The site step already copies `data/releases` whole, so the covers are published with no workflow change.
- Older app versions keep working: `cover` is still an https image address; unknown `bnCover` is ignored
  (`ignoreUnknownKeys`; the web parser ignores extra fields).
- The `releases/` code is identical in both repos. It is changed here (MyBooksNewGeneration) and copied to `MyBooks`.

### 2. New books in the apps

- List and book page: `cover` as given, else the generated title cover. No Open Library request for the list, no
  wsrv for these covers.
- Book page: when `cover` is null, the lookup chain's cover (Google Books) is still tried, as today.

### 3. Own copy for library books (both apps)

"Unreliable cover link" = host `rnod.bnportugal.gov.pt`, or the Pages covers folder above (deleted after 7 months).

- **Add from New books:** download the published cover (https) and store it as the book's photo
  (Android `CoverStore.save` → `cover:<file>`; web `uploadCover`). Then it syncs like any photo.
- **Add by ISBN with a BN cover:** download through `https://wsrv.nl/?url=<http BN address>` and store it as the photo.
- **Download fails:** the link is saved as today; the pass below retries.
- **One-time pass, then on each start:** books with an unreliable cover link are converted, at most 20 per start,
  one at a time; failures wait for the next start. Android runs it in the background after start-up sync; the web
  after the library loads.
- Both apps may convert the same book; the later write wins and both copies are the same picture.

### 4. Rollout (each step needs your OK)

1. PR here (job + both apps), CI green, merge.
2. Copy `releases/` to `MyBooks`, PR, merge.
3. Run the Releases job with **Rebuild all seven months** — only now.
4. Install on the Samsung (database backed up first); deploy web as usual.

## Decisions for you

1. **The job downloads BN covers over plain http.** BN's https is broken, so every route ends in an http fetch
   somewhere (wsrv does the same). This is server-side, for public images, and the apps stay https-only.
   The alternative is the job also going through wsrv: one more party that can fail. I'd pick direct http.
2. **The apps use wsrv.nl** (already used by the web) to fetch BN covers for books added by ISBN and for the pass.

## Tests

- Job: download success writes the file and sets `cover`; failure keeps `bnCover` and is retried next run; the run
  limit holds; a removed month's covers are deleted; non-image answers are rejected.
- Apps: adding from New books stores a photo; adding by ISBN with a BN cover stores a photo; a failed download keeps
  the link; the pass converts only unreliable links, never own photos or Google/Open Library links, and stops at 20.

## Left to the builder

Names, file layout, the exact image check, and how the pass is scheduled within existing start-up work.
