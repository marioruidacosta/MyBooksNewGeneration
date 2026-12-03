# MyBooks on Google Play

## Why

The user wants other people to be able to find MyBooks (the NG app, `com.mcosta.mybooks.ng`) on Google Play and
install it. They have paid the one-time developer fee; the account is **personal**.

## Goals

- A public Play listing that describes today's app truthfully, in English and Portuguese.
- A signed release bundle that works for strangers: book lookups, sign-in codes and the community all work in the Play
  version.
- A path the user can follow click by click: internal test, closed test, then production.

## Non-goals

- Automatic upload from GitHub (approach B below): later, if updates become frequent.
- Changing what the app does, translating the app itself (it stays in English), or the iPhone App Store.
- Paid services of any kind.

## Anti-goals

- A Play build in which Google Books lookups fail because Play re-signed it, or sign-in codes stop arriving when
  strangers sign up.
- Data-safety answers or a listing that say less than the app does (Play removes apps for that).
- The upload key, its passwords or any service key in the repository, in logs or in chat.

## Constraints

- **Personal account rule** (Google Play help, answer 14151465): a closed test with at least 12 testers opted in
  continuously for at least 14 days, then an application for production access. The user finds the testers (Google
  accounts) and invites them by email list or Google Group.
- **Only free services** besides the Play fee already paid.
- Only the user can do these:
  - Play Console forms, identity verification and Publish;
  - Google Cloud Console (the Books key restriction);
  - Supabase dashboard settings;
  - creating a Gmail account.
- What exists (`docs/play-release.md`, `store-listing/`, 6 Nov 2026):
  - `bundleRelease` signed with the upload key `C:\Users\mcosta\.mybooks-keys\mybooks-ng-upload.jks` (passwords in
    `local.properties`, never printed);
  - versionCode 3, versionName 2.0;
  - targetSdk 37;
  - the privacy and account-deletion pages on GitHub Pages;
  - listing texts in en-GB and pt-PT, the icon, the feature graphic, and six 1080×1920 screenshots made from HTML
    pages in `store-listing/source/` around the screen tests' pictures.
- **Sign-in email:** Supabase's built-in sender sends a few messages per hour. Brevo and the like rewrite a Gmail
  "from" address unless you own a domain, which the user doesn't.

## Approaches (how each version reaches Play)

- **A. Manual upload. Chosen by the user.** The release bundle is built and signed on this computer; the user drags it
  into Play Console. Nothing new to set up, no publishing key on GitHub; about 2 minutes of clicks per version. The first
  upload must be manual in any case.
- **B. Upload from GitHub Actions** with a Play API service account (free). One step per version for us, but a key with
  publishing rights stored as a GitHub secret, and about 15 minutes of Console forms first. Left for later.

## The work

1. **Release build**
   - versionCode 4, versionName 2.1 (my call: the first Play release since 2.0's bundle was made, and plenty is new).
   - `bundleRelease` built here, its signature checked (`jarsigner -verify` or `apksigner` on a universal APK made
     with bundletool, if available).
   - The upload key's SHA-1 checked against the doc's `79:D1:…:E1`.
   - The bundle's path handed to the user.
2. **Store listing** (`store-listing/README.md`, both languages), rewritten for today's app: library sync with the website
   and iPhone (optional account), ebooks (EPUB/PDF reader with highlights to quotes), the Physical library, Quotes
   (shared as pictures), New in Portugal, the community. Within Play's limits (name 30, short 80, full 4000, what's new
   500). "What's new" describes the first public release.
3. **Screenshots**
   - Six to eight new 1080×1920 phone screenshots from the screen tests' sample library, never real data: Home, a book,
     Quotes, the reader, the Physical library, New in Portugal, the year in review.
   - Made the way the README describes: screen tests, then the HTML frames, then headless Edge.
   - Any screen the tests don't picture yet gets a screenshot test (Robolectric, like `ScreenshotTest.kt`).
   - **The reader (my call, after the builder check):** Robolectric can't draw its WebView, so that one screenshot is
     taken on the user's phone with `adb exec-out screencap` while a free public-domain book from the app's Classics is
     open. It shows only the book's page, never the library. It goes in the same HTML frame as the others.
4. **Data safety** (`docs/play-release.md`), rewritten from `docs/privacy.html`:
   - **With an account** (optional), the library is stored on the server: books and notes, quotes, loans (names of
     people), challenges, bookcases, bookmarks, cover photos, settings. These count as collected, not shared, optional,
     for app functionality.
   - **The community:** as before.
   - `docs/privacy.html` gets loans (with the names of the people lent to) added to what the server keeps with an
     account: the sync tables hold `lent_to`, and Play compares the Data safety answers with that page (my call, after
     the builder check).
   - Encrypted in transit; deletion in the app and on the web page.
   - Not collected: location, contacts, device IDs, analytics, crash logs.
5. **Sign-in email and contact address:**
   - A new, dedicated Gmail account for the app (for example `mybooks.signin@gmail.com`), so the user's own address
     isn't shown to strangers (my call).
   - **Decided by the user:** the same app Gmail becomes the public contact address, replacing the personal one in the
     listing (`store-listing/README.md`, Play's contact email), `docs/privacy.html` and `docs/delete-account.html`. The
     user reads that inbox: Play requires a contact address someone reads. Its address is filled in once the user has
     created it (it is public, so it may go in the repository); until then the builder leaves a clearly marked
     placeholder and doesn't publish the pages.
   - 2-Step Verification and an app password, set in Supabase → Authentication → Emails → SMTP (`smtp.gmail.com`,
     port 465).
   - Free, about 500 messages a day, and Gmail sends its own address, so it passes Gmail's checks.
   - Then the rate limit for emails in Supabase raised to match.
   - The steps go in `docs/social-setup.md`.
   - The user creates the account and pastes the app password into Supabase. It never passes through chat or the
     repository.
6. **Play's reviewers (decided by the user):**
   - A free review mailbox outside Google (for example Outlook.com), created by the user. Google often blocks sign-ins
     to a Gmail from unfamiliar computers.
   - Play's App access form gets the mailbox address and password, with the steps: in MyBooks, More › Settings ›
     Community (or the website's sign-in), enter that address, read the 6-digit code in the mailbox, enter it.
   - The guide gives those steps as text to paste. The password goes only into Play Console; never into the
     repository or chat.
   - The guide also says the whole library works without an account, and the account only adds sync and the community.
7. **Google Books key:** after the first upload, Play shows the app signing key's SHA-1. The user adds it to the Books
   key's Android restriction next to the upload key's; the doc already says how. Checked by installing the
   internal-test build from Play and looking up an ISBN.
8. **The release guide** (`docs/play-release.md`), rewritten as the user's checklist in order:
   1. Internal test: upload, install from Play, check the Books lookup and sign-in.
   2. Closed test: the testers list, the opt-in link, 14 days, keep them in.
   3. Production application.
   4. After that, each update means a higher versionCode, a new bundle and an upload.
9. **Testers' page (my call):** a short page `docs/test.html` on GitHub Pages, in English and Portuguese. It says what
   MyBooks is and how to join the test, with the Play opt-in link once the user has it, so the user can send one link
   to friends.

## Left to the builder

- Which screens beyond the seven named get screenshots, and the HTML frames' captions.
- Whether the bundle check uses bundletool (only if it's already on this computer; nothing new installed).
- The exact wording of the listing, within the limits and saying nothing the app doesn't do.
