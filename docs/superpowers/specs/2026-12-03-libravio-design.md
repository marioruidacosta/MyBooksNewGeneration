# Libravio: the new name and the owl

## Why

"MyBooks" is crowded on the stores: two book apps are called "My books", and MyBook is a large ebook service. The
app gets a name of its own, **Libravio** (chosen by the user on 3 Dec 2026), before its first Google Play release. It
also gets a mascot that is the app icon too: **an owl in round glasses**. Libravio was free on a web search of apps and
companies, and libravio.app and libravio.pt were unregistered. The user checks trademarks in TMview themselves.

## Goals

- Everywhere a person sees the app's name, it says Libravio: Android, the website and its iPhone install, the public
  pages, the Play listing and its images, and shared pictures.
- The icon on every platform is the owl's face on teal. The full reading owl (with its open book) is the mascot inside
  the app and on the pages.
- A later rename is a one-line change in each app.

## Non-goals

- Renaming code: packages, classes, modules, the repository, workflows, comments that describe history.
- The website address `https://marioruidacosta.github.io/MyBooksNewGeneration/` and its paths. Their links are
  already in the app, in Play's forms and in the privacy page.
- The Android app id `com.mcosta.mybooks.ng` (decided by the user: keep it, so installed copies update).
- A mascot name, or new screens built around the owl. (The launch animation is the one place it moves; see below.)

## Anti-goals

- Old backups that no longer open, or old links that break.
- A blurry or badly cropped icon at any size, including Android's round and squircle masks and the one-colour themed
  icon.
- "MyBooks" left anywhere a person sees it. Tests and their fixtures follow the change.

## Decided with the user

- **Name:** Libravio. The debug build is "Libravio NG" (today "MyBooks NG"), so the two can be told apart on one phone.
- **Icon: version 2 of the mockups.** The owl's face (brown body, cream face, round glasses, gold beak, ear tufts) on
  the app's teal `#1f5f5b`, with no book. The themed icon is the owl's one-colour silhouette with its eyes cut out.
- **Mascot: version 1.** The same owl, holding an open book with a teal cover and cream pages.
- **Approach 1a:** one constant for the name: `APP_NAME = "Libravio"` in Kotlin common code, and
  `APP_NAME = 'Libravio'` in the web code. Every user-visible text that names the app uses it. Tests check through it.
- **Approach 2a:** the artwork is hand-written vector art, drawn in this repository, in the app's colours (paper
  `#fbf7f0`/`#f4ecdf`, ink `#1e1b16`, teal `#1f5f5b`, brown `#8b5a44`/`#7a5c2e`, gold `#c99a2e`, cream `#f4e3c8`).
  Free; a designer later would replace the same files.

- **Launch animation (1b, decided by the user after the builder check).**
  - Today every start animates "My" rising, then "Books", then a shelf line drawing under them
    (`shared/.../ui/components/LaunchIntro.kt`, `web/src/shell/LaunchIntro.tsx` with `theme.css`).
  - New sequence: the owl's face appears first, then the word (`APP_NAME`, never split by hand) rises beside it, then
    the shelf line draws under both. The whole thing keeps today's length and today's "reduced motion" behaviour.
  - `LaunchIntro.test.tsx` changes from `['My', 'Books']` to the new parts.
- **Contact address (2b, decided by the user).** A new Gmail, `libravio.app@gmail.com` (already created by the user),
  replaces `shelfiethebooklibrarymanager@gmail.com` everywhere:
  - the public pages, the store listing and the guides;
  - the Play contact email;
  - Supabase's SMTP user and sender. The user sets the app password and enters it in Supabase; the guide says how.

  `scripts/check-public-pages.py` also fails on the old address.

## Approaches

- **Name in code:**
  - **a. One shared constant. Chosen.** Slightly more work now; a future rename is one line.
  - **b. Replace the word in place.** Quicker now; the next rename means searching again.
- **Artwork:**
  - **a. Vector art drawn here. Chosen.** Free, sharp at every size, easy to tweak; the style stays simple and flat.
  - **b. A designer.** Richer, but it costs money or a favour, and time.

## What changes

1. **The artwork, one source.**
   - `art/owl/` holds the master SVGs, viewBox 512, nothing else in them:
     - `owl-face.svg`: the face, centred, for the icon foreground;
     - `owl-reading.svg`: the mascot;
     - `owl-mono.svg`: the one-colour silhouette.
   - Everything else is built from them by a script (`scripts/build-icons.*`, free tools only: headless Edge or
     Chromium for PNGs, as the store screenshots already are). The script's outputs are committed.
2. **Android icon.**
   - `ic_launcher_foreground.xml` and `ic_launcher_monochrome.xml` become vector drawables of the owl's face, kept
     within the adaptive-icon safe zone (the middle 66 of 108 dp), so no mask cuts it.
   - `@color/ic_launcher_background` becomes teal `#1f5f5b`.
   - Any legacy PNG mipmaps are replaced to match.
3. **Android name.**
   - The `app_name` values in `androidApp/build.gradle.kts` become "Libravio" (release) and "Libravio NG" (debug).
   - Every visible text with "MyBooks" uses `APP_NAME`. That includes:
     - the home screen's title (`HomeScreen.kt`);
     - "Join the Libravio community";
     - the notification, sign-out, delete-account and DRM messages;
     - the year in review's title;
     - the quote picture's mark (`QuotePictureDrawing.kt`).
   - The Android log tag (`AuthPlatform.kt`) and code names stay.
4. **The mascot in the app** (Android: an `ImageVector` in common code built from the same paths; website: an inline
   SVG component), at about 96 dp, above the text of:
   - Quotes with no quotes;
   - the home screen with no books;
   - the sign-in screen's first step.
5. **Website and iPhone.**
   - `index.html`: the `<title>` and `apple-mobile-web-app-title`.
   - `manifest.webmanifest`: `name` and `short_name`.
   - `apple-touch-icon.png`, `icon-192.png`, `icon-512.png` and `icon-maskable-512.png` from the owl's face, the
     maskable one within its safe zone.
   - A favicon.
   - Every visible text with "MyBooks" through the web's `APP_NAME`, including the quote picture's mark
     (`drawPicture.ts`).
   - The same three empty or sign-in places get the mascot.
6. **Public pages** (`docs/*.html`): a small reading owl at the top of each page and the owl as their favicon (my
   call, after the builder check: the Goals say "on the pages"). The name and their titles say Libravio:
   - privacy: the Android app id stays written as it is;
   - account deletion, testers, community rules, the index.

   `scripts/check-public-pages.py` fails while "MyBooks" shows in their text, except in the app id and the
   `MyBooksNewGeneration` address.
7. **Store listing.**
   - `store-listing/README.md` and `paste/`: the name, short and full descriptions, and what's new say Libravio, in
     English and Portuguese, within the limits (`check-listing.mjs`).
   - `icon-512.png` is the new icon.
   - `feature-graphic-1024x500.png` shows the reading owl and the name.
   - The seven screenshots are made again, since the home screen's title changes.
8. **Guides.** `docs/play-release.md` and `README.md` use the new name where they mean the product. The guide tells the
   user to set Supabase's email sender name to "Libravio", and to search TMview for "libravio" before creating the
   Play listing.

## My calls after the builder check

- **Downloaded file names** say Libravio, through `APP_NAME` in lower case: `libravio-backup-*.zip`,
  `libravio-goodreads.csv`, `libravio-quote`, `libravio-<year>`. Reading old backups still works, as they are
  recognised by content, not by name.
- **The notification icon** (`ic_notification.xml`) is redrawn from the owl's silhouette.
- **The native iOS shell** (`iosApp/icon.svg`, `project.yml`) gets the new name and icon. It still builds in CI; there
  is no App Store app.
- **Storage names stay:** IndexedDB, caches and preference keys, so nothing on people's devices is lost.
- **The owl mockups** chosen by the user are copied into `art/owl/reference/`. The brainstorm folder is not in git.

## Constraints

- No new dependencies, no paid tools.
- The backup format doesn't change, and "Not a MyBooks backup file" only changes its wording: the check itself stays.
- Tests are updated with the change; Android and web gates green. Each picture checked by eye: icons at 48 and 512
  px, the themed icon, the store images.

## Left to the builder

- The owl's exact curves and proportions, within the mockups' look (versions 1 and 2 of the owl mockups).
- How the icon script is written, and the favicon's format.
- The exact wording of each text that now says Libravio.
