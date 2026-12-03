# Google Play Release Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Everything the user needs to put MyBooks on Google Play for the public: a signed 2.1 bundle, a truthful listing in English and Portuguese with new screenshots, the Data safety answers, the reviewers' access, the sign-in email set-up, a testers' page and a step-by-step guide.

**Architecture:**
- **Code:** only the version and new Robolectric screenshot tests.
- **Docs:** the rest is in `docs/` (published by GitHub Pages on merge) and `store-listing/`.
- **The user's own steps:** Console forms, Gmail and Outlook accounts, Supabase and Google Cloud settings. They go in the guide, not in code.

**Tech Stack:** Gradle `bundleRelease`, JDK `keytool`/`jarsigner`, Robolectric screenshot tests, HTML frames rendered by headless Edge, Node for a length check.

**Spec:** `docs/superpowers/specs/2026-12-02-play-store-release-design.md`

## Global Constraints

- Branch `feature/play-release`. Commits end with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- **Never** open, print or commit `local.properties` beyond `sdk.dir`, the keystore, its passwords, the app Gmail's app password or the review mailbox's password. These go only into Play Console or Supabase, typed by the user.
- No new dependencies; no paid services.
- **The app Gmail's address (`APP_EMAIL`):**
  - Before Task 2, ask the user to create the app Gmail and give its address.
  - Until it arrives, Task 2 writes the placeholder `APP_EMAIL_HERE`, and the branch is not merged. A test fails while the placeholder remains.
- **Version:** versionCode 4, versionName 2.1.
- **Upload key SHA-1:** `79:D1:0B:F4:54:3A:F2:91:87:19:B2:D0:A8:68:5A:05:12:BF:DB:E1`.
- **Play text limits:** name 30, short description 80, full description 4000, what's new 500 characters, counted as Unicode code points.
- **Screenshots:** 1080×1920 PNG. Sample data only: the screen tests' sample library, and a public-domain Classics book for the reader.
- **Web gate:** `bash $SP/webgate.sh` (`WEB GATE OK`). **Android gate:** `bash $SP/androidgate.sh` (`ANDROID GATE OK`).

## Review Focus

1. **Portuguese texts over Play's limits** (accents and "…" count as one character each): the check counts code points per field. Pinned by Task 3's `check-listing.mjs` run on both languages.
2. **The personal address left anywhere public:** `grep -rn "mario.rui.dacosta" docs store-listing` must print nothing (the specs and plans in `docs/superpowers` are excluded). Pinned by Task 2's grep step.
3. **The Data safety answers saying less than `privacy.html`:** every item the privacy page lists as stored on the server appears in the table. Pinned by Task 5's comparison step.
4. **A bundle signed with the wrong key, or with the old version:** pinned by Task 1's `keytool -printcert` SHA-1 check and a `versionCode` read from the bundle's manifest.
5. **A screenshot showing real data:** every frame uses `androidApp/build/screenshots` or the one reader capture. Pinned by Task 4's step listing each frame's image source.

---

### Task 1: Version 2.1 and a checked release bundle

**Files:**
- Modify: `androidApp/build.gradle.kts:21-22`
- Create: `scripts/check-bundle.sh`

**Interfaces:**
- Produces: `scripts/check-bundle.sh <aab>`. It prints `SIGNER OK <sha1>` and `VERSION OK 4 2.1`, or fails with what differs. It prints no secrets.

- [ ] **Step 1: Write `scripts/check-bundle.sh`**
  - The SHA-1 comes from `keytool -printcert -jarfile "$1"`.
  - Signing is checked with `jarsigner -verify "$1"`; the output must contain `jar verified`.
  - The versions come from `unzip -p "$1" base/manifest/AndroidManifest.xml`, a protobuf, so match the bytes with `strings`. Or use `bundletool dump manifest`, if bundletool is already in the SDK; install nothing.
  - Compare against the constants in Global Constraints.
- [ ] **Step 2: Run it on today's bundle**
  - Run: `./gradlew :androidApp:bundleRelease -q && bash scripts/check-bundle.sh androidApp/build/outputs/bundle/release/androidApp-release.aab`
  - Expected: `SIGNER OK …` and a VERSION failure, because the bundle is still at 3 / 2.0.
- [ ] **Step 3: Set versionCode 4, versionName "2.1"**
- [ ] **Step 4: Rebuild and check again.** Expected: `SIGNER OK 79:D1:…:E1` and `VERSION OK 4 2.1`.
- [ ] **Step 5: Commit** — `git add androidApp/build.gradle.kts scripts/check-bundle.sh && git commit -m "Release 2.1 (versionCode 4), with a bundle check"`

### Task 2: Privacy page, contact address, account deletion

**Files:**
- Modify: `docs/privacy.html` (the server list in "The website and iPhone version"; the contact at :94; the "last updated" date)
- Modify: `docs/delete-account.html:36`
- Modify: `store-listing/README.md:120`
- Create: `scripts/check-public-pages.sh`

**Interfaces:**
- Produces: `scripts/check-public-pages.sh`, which exits 1 when `docs/*.html` or `store-listing/` contain `mario.rui.dacosta` or `APP_EMAIL_HERE`. It prints the hits.

- [ ] **Step 1: Write `scripts/check-public-pages.sh`, and run it.** Expected: FAIL, listing the 3 personal-address hits.
- [ ] **Step 2: Make the changes**
  - Swap the personal address for `APP_EMAIL` (or `APP_EMAIL_HERE`), in the mailto links too.
  - The privacy server list gains "loans (including the names of the people you lend books to)".
  - Set the date to the day of the change, for example "3 December 2026".
  - The Android paragraph says the app works without an account. With one, the library syncs the same as on the website: one sentence.
- [ ] **Step 3: Run the check.** Expected: PASS once `APP_EMAIL` is in. With the placeholder it FAILs on `APP_EMAIL_HERE` alone; record a Ruling and keep the branch unmerged.
- [ ] **Step 4: Commit** — `git commit -m "Privacy: loans on the server; the app's own contact address"`

### Task 3: The store listing, in English and Portuguese

**Files:**
- Modify: `store-listing/README.md` (both languages: name, short, full, what's new; the images table)
- Create: `store-listing/check-listing.mjs`

**Interfaces:**
- Produces: `node store-listing/check-listing.mjs`.
  - It reads `README.md` and takes each field from the `> ` quoted block under its bold label (`**App name**`, `**Short description**`, `**Full description**`, `**What's new**`, and the Portuguese `**Nome da app**`, `**Descrição breve**`, `**Descrição completa**`, `**Novidades**`).
  - It prints `field: n/limit` for each and exits 1 if any is over or missing.

- [ ] **Step 1: Write the check and run it on today's README.** Expected: it passes, or fails only on the missing Portuguese "Novidades". Either result proves the parsing works.
- [ ] **Step 2: Rewrite both listings.**
  - Keep: the shelves, progress, scanning, Goodreads, the challenge and statistics, the widget, New in Portugal, the community.
  - Add:
    - an optional account that syncs the library with the website and an iPhone;
    - ebooks: EPUB and PDF, highlights become quotes, read aloud, free classics;
    - the Physical library (bookcases, and where each book is);
    - Quotes, all in one place and shared as pictures.
  - Don't claim anything the app doesn't do: no ads, no tracking, still true.
  - "What's new" and "Novidades" describe the first public release.
- [ ] **Step 3: Run the check.** Expected: every field within its limit; exit 0.
- [ ] **Step 4: Commit** — `git commit -m "Store listing for today's app, in English and Portuguese"`

### Task 4: New screenshots

**Files:**
- Modify: `androidApp/src/test/kotlin/com/mcosta/mybooks/ScreenshotTest.kt`, adding `quotesLight()`, `bookcaseLight()` and `releasesMonthLight()`, each `@Config(qualifiers = TALL)` and using the sample library. Each writes `build/screenshots/<name>-light.png` through the existing `shoot(...)`.
- Create/modify: `store-listing/source/01-home.html` … `07-year.html` (one frame per screenshot, same style as today's)
- Create: `store-listing/screenshots/01-home.png` … `07-year.png`; delete the old six that are no longer used
- Create: `store-listing/source/reader-phone.png` (the one phone capture)

**Interfaces:**
- Consumes: the existing `shoot(name, dark, ready, look) { … }` and `sampleLibrary()` in `ScreenshotTest.kt`. Quotes are added to the sample books through the test's quote DAO, in the same way `sampleLibrary` saves books.

Frames, in order:
1. home (`home-light.png`)
2. book (`book-light.png`)
3. quotes (new)
4. reader (phone capture)
5. bookcase (new)
6. New in Portugal (new `releases-month-light.png`)
7. year (`year-review-light.png`)

- [ ] **Step 1: Write the three tests.** Run them: `./gradlew :androidApp:testDebugUnitTest --tests "*ScreenshotTest.quotesLight" --tests "*ScreenshotTest.bookcaseLight" --tests "*ScreenshotTest.releasesMonthLight"`. Expected: PASS, and the three PNGs exist in `androidApp/build/screenshots/`.
- [ ] **Step 2: Capture the reader on the phone.** The phone install needs the user's OK; the app is already installed, so only a capture is needed.
  1. Ask the user to open a Classics book, for example *Pride and Prejudice*, at a page of text.
  2. Run: `adb -s R5CN701GNWE exec-out screencap -p > store-listing/source/reader-phone.png`.
  3. Look at it: only the book's page and the reader's controls show.
- [ ] **Step 3: Write the seven frames and render them.**
  - Headline in English, as today's frames do.
  - Render with `msedge --headless=new --hide-scrollbars --window-size=1080,1920 --screenshot=<out> <frame>`. Use Playwright's Chromium if Edge isn't found.
- [ ] **Step 4: Check the images.**
  - Every PNG is 1080×1920.
  - `grep -o 'src="[^"]*"' store-listing/source/0*.html` lists only `androidApp/build/screenshots/…` and `reader-phone.png`.
  - Open each one and look at it.
- [ ] **Step 5: Run the Android gate, then commit.** `git commit -m "Store screenshots: quotes, reader, bookcases, New in Portugal"`

### Task 5: Data safety, reviewers, sign-in email, and the guide

**Files:**
- Modify: `docs/play-release.md` (rewritten)
- Modify: `docs/social-setup.md` (the email-sending section around :165)

- [ ] **Step 1: Rewrite the Data safety table from `docs/privacy.html`.**
  - With an account (optional, for app functionality, not shared): the library, which is books, notes and reviews, quotes, loans with people's names, challenges, bookcases and places, bookmarks, cover photos and settings.
  - Plus the community rows already there.
  - Data is encrypted in transit, and deletion is available in the app and on the web page.
- [ ] **Step 2: Compare.** Every server item named in `privacy.html` must map to a table row. Write the mapping into the commit message body.
- [ ] **Step 3: Write the guide as the user's checklist**, in this order:
  1. Create the app Gmail and set 2-Step Verification.
  2. Create its app password.
  3. Supabase: Authentication → Emails → SMTP, host `smtp.gmail.com`, port 465, user = `APP_EMAIL`, sender name "MyBooks". Then raise the email rate limit to about 100 an hour.
  4. Create the review mailbox on Outlook.com.
  5. Play Console › Create app.
  6. Keep Play App Signing on.
  7. Internal test:
     - upload the `.aab`;
     - add the Play signing key's SHA-1 to the Google Books key;
     - install from Play;
     - look up an ISBN and sign in.
  8. App content:
     - the privacy and deletion URLs;
     - App access: "Some functionality is restricted". Paste this text: in the app, More › Settings › Community (or the website), enter the review address, read the 6-digit code in that mailbox and enter it; the whole library works without an account.
     - Ads, content rating, target audience 13+, Data safety.
  9. Store listing: texts from `store-listing/README.md`, images from `store-listing/`.
  10. Closed test:
      - a testers list or Google Group of at least 12 people;
      - the opt-in link goes into `docs/test.html`;
      - 14 days, keeping everyone in.
  11. Apply for production.
  12. Each update afterwards: a higher versionCode, then `bundleRelease`, then `scripts/check-bundle.sh`, then upload.
- [ ] **Step 4: Update `docs/social-setup.md`.** It names the dedicated Gmail SMTP set-up. It says Brevo and the like rewrite a Gmail sender without your own domain, and points to the guide.
- [ ] **Step 5: Check and commit.**
  - `scripts/check-public-pages.sh` still behaves as in Task 2 (the guide may name `APP_EMAIL`).
  - `git commit -m "Play release guide: Data safety, reviewers' access, sign-in email"`

### Task 6: The testers' page

**Files:**
- Create: `docs/test.html` (same `style.css` as `privacy.html`; English, then Portuguese)
- Modify: `docs/index.html` (a link to it, beside the privacy link)

- [ ] **Step 1: Write the page.**
  - What MyBooks is, in two lines.
  - What testing asks: keep the app installed for 14 days and say what breaks.
  - How to join:
    1. Open the link while signed in with the Google account you gave.
    2. Accept.
    3. Install from Play.
  - Until the user has the opt-in link, the page asks people to email `APP_EMAIL` to be added. Play creates that link
    only after the merged privacy page is live and the forms are filled, so it mustn't block the merge.
  - The link goes in with a one-line follow-up commit, which the guide's step 10 names.
- [ ] **Step 2: Check it renders.** Run: `msedge --headless=new --window-size=390,844 --screenshot=$SP/test-page.png docs/test.html`, then look at it.
- [ ] **Step 3: Run the web gate**, since `docs/` is published with the site, then commit: `git commit -m "A page for testers"`.

### Task 7: The bundle to upload

- [ ] **Step 1: Build and check.** Run `./gradlew :androidApp:bundleRelease` and `bash scripts/check-bundle.sh androidApp/build/outputs/bundle/release/androidApp-release.aab`. Expected: `SIGNER OK` and `VERSION OK 4 2.1`.
- [ ] **Step 2: Copy it outside the repository**, to `C:\Users\mcosta\.mybooks-releases\mybooks-2.1-4.aab`, and give the user that full path.
