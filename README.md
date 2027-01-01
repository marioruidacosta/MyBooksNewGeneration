# Libravio

(Repository *MyBooksNewGeneration*; the app was called MyBooks NG until December 2026.)

The new generation of [MyBooks](https://github.com/marioruidacosta/MyBooks): the same app with a reworked look and reading flow, installed side by side with MyBooks (app id `com.mcosta.mybooks.ng`). "New books in Portugal" reads the lists published by the MyBooks repository.


A personal book library for Android and iPhone. Scan a book's barcode to add it, give it a 1–5 star score,
keep notes, and track every book as **Reading** (with start date and progress), **To read** (you own it),
**Read**, **Did not finish** or **To buy**.
Your library is kept on your devices and on the server of your account, so all your devices show the same books; you can
also export/import it as a .zip backup from Settings.

## Features

- **Scan barcode** (Add button → Scan barcode): reads the ISBN on the back cover and fills in title,
  author, cover, publisher, year and pages. Sources, in order: **BNP / PORBASE** (Biblioteca Nacional
  de Portugal), **Google Books**, **Open Library**. If the first source to find the book has no cover,
  the others are asked for one.
  Scanning a book you already have opens it. Not found / offline → enter the details by hand.
- **Scan a pile** (Scan books, also on the website): one choice under the camera, *Add everything I scan as* To read, To buy or
  Read (without a finish date), adds each new book by itself, with Undo per book. *Ask me* waits for a choice for each book, and
  is back every time the scanner opens. Books already in the library are left as they are.
- **Library** tabs: All / Reading / To read / Read / Did not finish / To buy, plus search by title or author.
- **Changing your mind**: a new status on a book's page can be undone, which brings back its page, percentage and dates (also on
  the website). Swiping a book away in the list asks first when its ebook, bookmarks or highlights would go with it.
- **Reading**: the start date is recorded when a book moves to Reading (tap *Change* to edit it);
  update progress by page number or percentage. Reading books show a progress bar in the list.
- **Book page**: change status, tap stars to rate (tap the same star again to clear), write notes
  (saved automatically). Marking a book Read records the date, and *Finished!* asks for a score and what
  you will remember, which is added to the notes. *Read again* starts a Read book over
  and keeps its dates: the *Reading* section lists every time it was read, and an earlier one can be added.
- **Cover photo**: when no cover is found, tap the empty cover on the book page (or *Take photo* in
  the edit form) to photograph the book with the phone's camera app. Photos are shrunk to about
  1000 px and stored privately in the app. A cover link that may stop working (the National Library's, a friend's
  photo, any other website's) is saved the same way. Friends see the photo of a shared book through a public copy, which
  goes when the book is marked "Don't share" or deleted and when sharing is turned off (then a club keeps it while it
  shows the book).
- **Community** (optional, needs a Supabase project, see [docs/social-setup.md](docs/social-setup.md)):
  sign in with an email code, choose a username, find people, send and accept friend requests,
  block and report, choose who sees your activity, delete your account. Your library itself is private to your account.
- **Invitation link** (community): Community → People has a personal link to share or copy. Whoever opens it on the website and
  accepts becomes a friend at once; someone without an account can create one there first. A link works for 30 days, a new one
  turns the old one off, and it never works for someone you blocked.
- **Activity** (community): starting, finishing, rating, reviewing and reading progress are shared
  automatically (switch off in Account, or per book with *Don't share this book*). The Activity
  screen shows your friends' and public readers' entries; like them, see who liked, report, or add
  the book to your own library. Reviews are a separate field from your private notes.
- **Book suggestions** (community): suggest a book to friends, with an optional note, from its page or
  the feed. It arrives under *Suggested to you* in Community, with a badge; add it to To read or To buy,
  or dismiss it. On Android a background check notifies you about once an hour (can be turned off in Settings).
- **Book clubs** (community): read a book together with friends. Start a club from Community → Book clubs, invite friends, and
  everyone can suggest books and like the others' suggestions; the organiser chooses what to start, up to five books at once,
  with a finish date if wanted. Tap a club's book for its details and to add it to your library. Invitations, suggestions and
  new readings appear in the bell, and as notifications on Android within about 15 minutes (can be turned off in Settings).
  Each member's progress comes from their own library, and a book marked *Don't share* stays hidden until they choose to show it.
  Suggesting or starting such a book with a cover photo asks first whether the club may see its cover.
- **Physical library** (More → Physical library, also on the website): draw the real bookcases in your
  home, room by room, with columns that can have different numbers of shelves, and put each paper book
  on a shelf, optionally in left-to-right order. Pick books from your library on all three; on Android
  you can also scan their barcodes. A book's page shows where it is. The same shelves can also be seen as
  a **Network** (books linked by author and tag) or a **Sunburst** (rings by place or by tag). Bookcases and
  places sync between your devices and are never shared.
- **New books in Portugal**: what was published each month (from the National Library's legal
  deposit records), by genre, for the current month and the six before it. Add a book to your library, or
  open it at Bertrand, Almedina, Wook or Fnac. Built nightly by a GitHub Actions job; see
  [docs/releases-setup.md](docs/releases-setup.md).
- **Quotes** (More → Quotes, also on the website): every quote you've saved, newest first, each on its book's
  colour; search by words, book or author, and share one as a picture (paper, the book's cover, the title and
  author) through the share sheet, or as a download on a computer.
- **Staying signed in**: each device keeps its own session. After 90 days without use it asks you to sign in again, and
  your library stays on the device. A nightly job on the server ends sessions of devices that never come back.
- **Up next**: under *Reading now*, five places for the books to read next, chosen from To read and put in order by hand
  (tap a book to start it; its own page has *Add to Up next* too). Below, *Ideas from your shelves*: up to three books from
  To read, each with its reason (the next in a series, an author given 5 stars, or how long it has been waiting).
- **Welcome back**: after two weeks or more away, home asks once about the book last being read ("Still reading …?"):
  *Still reading* takes the page it is at now, *Finished* the day (or "Don't know"), and *Stopped* moves it to Did not
  finish, with Undo. The same on Android and the website.
- **Readings**: a book read more than once keeps every reading. The *Reading* section of its page lists them, each to
  change or delete, and *Add an earlier reading* adds one (an old one may have no dates), also to a book being read for
  the first time or not finished. Each counts in the challenge and the review of its own year. Readings sync between
  your devices and are in the backup.
- **Looks** (Settings → Theme, on the website in the avatar's menu): Libravio, Reading Room, Azulejo, Card Catalogue, Paperback
  and Ink, each with its own typefaces, colours and drawn covers, and the same on Android and the website. Classic stays as it
  was, light, dark or as the device is set; Android can also use the wallpaper's colours.
- **Settings**: export the library, including cover photos, to a `.zip` file / import it back
  (older `.json` backups still import; merges, never deletes).

On Android, scanning uses Google's code scanner from Google Play services, so the phone needs Play
services (almost all Android phones have them). No camera permission is requested.

## Project layout

One Kotlin Multiplatform codebase:

- `shared/`: everything common to both apps (book data and rules, Room database, BNP / Google /
  Open Library lookups, backups, ViewModels and the Compose Multiplatform screens). Platform parts
  (barcode scanner, camera, file pickers, photo shrinking, SQLite driver) sit behind small interfaces
  in `androidMain` and `iosMain`.
- `androidApp/`: the Android app shell.
- `iosApp/`: the iPhone app shell (an XcodeGen project, generated and built in GitHub Actions).
  See [docs/ios-setup.md](docs/ios-setup.md) for installing it on an iPhone through TestFlight.

## Build

Requirements: JDK 17+ (built with Java 25) and the Android SDK (platform `android-37.0`).
Point the build at the SDK in `local.properties` (not committed):

```properties
sdk.dir=C\:\\Users\\<you>\\devtools\\android-sdk
```

### Google Books API key (recommended)

Without a key, Google Books requests share Google's anonymous daily quota, which is usually used up
(HTTP 429). The app then falls back to Open Library, which knows far fewer books. A free key gives
you your own quota (1,000 requests/day by default):

1. In [Google Cloud Console](https://console.cloud.google.com/) create a project (no billing needed).
2. *APIs & Services → Library* → enable **Books API**.
3. *APIs & Services → Credentials → Create credentials → API key*.
4. Optional but sensible: edit the key and under *API restrictions* allow only **Books API**.
   Leave *Application restrictions* at **None** — the app calls the API directly, so an
   "Android apps" restriction makes every request fail with "API key rejected".
5. Add it to `local.properties` and rebuild:

   ```properties
   GOOGLE_BOOKS_API_KEY=AIza...
   ```

The key is compiled into the APK, so don't share the APK publicly.

Then:

```sh
./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest   # tests
./gradlew :androidApp:assembleDebug   # → androidApp/build/outputs/apk/debug/androidApp-debug.apk
```

## Website

`web/` is a React site that works as another synced device for the Libravio app: sign in with the same email code and
you see the same library, and edits on either side reach the other within seconds. It also does the add-a-book
search, import/export, tidy-up, the community (feed, friends, profiles, reviews), reading challenges, New books in Portugal
(the same published lists as the apps) and Quotes.

It lives at https://marioruidacosta.github.io/MyBooksNewGeneration/app/ (the pages in `docs/` stay at the site root).

Run it locally (Node 18):

```bash
cd web
npm ci
# .env.local, not committed: VITE_SUPABASE_URL=https://<project>.supabase.co and VITE_SUPABASE_ANON_KEY=<anon key>
npm run dev        # http://localhost:5173/MyBooksNewGeneration/app/
```

Test it with `npm run lint`, `npm test -- --run` and `npm run build`. The site uses only the public anon key; the
`service_role` key is never used. To publish it, follow the production steps in [docs/social-setup.md](docs/social-setup.md).

### On iPhone

There is no App Store app and no sideloading: the website installs as an app. In Safari open
https://marioruidacosta.github.io/MyBooksNewGeneration/app/, tap Share, then Add to Home Screen. MyBooks then opens full
screen with its own icon, has a bottom bar for the main pages, and opens your library with no connection (it is kept on
the device; changes made offline are sent when you are back online, and a short offline spell never signs you out).

- **Sign in once more.** iOS gives the installed app its own storage, apart from Safari's, so the first time you open it
  you sign in again with the email code. The site says so in a one-time hint in Safari.
- **Updates.** A new version waits quietly and shows "New version available. Reload" (held back while changes are still
  being saved); it also applies by itself the next time you open the app from cold. Nothing reloads under your hands.
- **What is stored on the device:** the app itself (so it opens offline), your library and your own cover photos in the
  browser's database, per account. Nothing from Supabase (rows, sign-in, signed links) is cached by the service worker;
  the public book-news files and the public covers of the book databases (for up to 30 days) are.
- `npm run check:reproducible` (in `web/`) builds twice and checks that the service worker is byte for byte the same, so
  the 3-hourly news deploys are not offered as updates.

## Google Play

The signed release bundle (`./gradlew :androidApp:bundleRelease`), the privacy policy and the account-deletion page
are ready; see [docs/play-release.md](docs/play-release.md) for the upload key and the Play Console steps.

## Install on an Android phone

**Option A — USB cable (adb)**

1. On the phone: Settings → About phone → tap *Build number* 7 times to enable Developer options.
2. Settings → System → Developer options → enable *USB debugging*.
3. Connect the phone, accept the "Allow USB debugging?" prompt, then run:

   ```sh
   <sdk>/platform-tools/adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk
   ```

**Option B — copy the APK**

Copy `androidApp-debug.apk` to the phone (cable, Google Drive, email…), open it from the Files app and
allow *Install unknown apps* for that app when asked.

Reinstalling a newer build with `adb install -r` (or over the top) keeps your library.
Uninstalling the app deletes it — export a backup first.
