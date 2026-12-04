# Releasing Libravio on Google Play

Libravio goes on Google Play for anyone to find and install. The developer account is personal and already paid. A
personal account must run a **closed test with at least 12 testers for 14 days in a row** before it can apply for
production ([Google Play help](https://support.google.com/googleplay/android-developer/answer/14151465)).

## What is ready

| | |
|---|---|
| App id | `com.mcosta.mybooks.ng` · versionCode 4 · versionName 2.1 |
| Bundle | `./gradlew :androidApp:bundleRelease` → `androidApp/build/outputs/bundle/release/androidApp-release.aab`, signed with the upload key |
| Bundle check | `python scripts/check-bundle.py <aab>` prints `SIGNER OK …` and `VERSION OK 4 2.1` (no passwords involved) |
| Upload key | `C:\Users\mcosta\.mybooks-keys\mybooks-ng-upload.jks`, alias `upload`; passwords in `local.properties` (`RELEASE_*`) |
| Upload key SHA-1 | `79:D1:0B:F4:54:3A:F2:91:87:19:B2:D0:A8:68:5A:05:12:BF:DB:E1` |
| Privacy policy | https://marioruidacosta.github.io/MyBooksNewGeneration/privacy.html |
| Account deletion | https://marioruidacosta.github.io/MyBooksNewGeneration/delete-account.html |
| Testers' page | https://marioruidacosta.github.io/MyBooksNewGeneration/test.html |
| Listing texts and images | [store-listing/](../store-listing/README.md) (`node store-listing/check-listing.mjs` checks Play's length limits) |

**Back up the upload key**: copy the `.jks` file and the four `RELEASE_*` lines from `local.properties` to a password
manager. If the upload key is lost, Google can replace it (Play Console › App integrity), but that takes days.

## Your checklist, in order

### Before Play: email

1. **The app's Gmail.**
   - The app's Gmail is `libravio.app@gmail.com`; it is the address strangers see. Turn on 2-Step Verification
     (Google Account › Security).
   - Then create an **app password** at https://myaccount.google.com/apppasswords (it is often missing from the
     Security menu), named "Supabase". Google shows it as four groups of four letters: use the 16 letters without the
     spaces.
   - Keep the app password in your password manager; it goes only into Supabase.
2. **Sign-in codes through that Gmail.** Supabase › Authentication › Emails › SMTP Settings › enable custom SMTP:

   | Field | Value |
   |---|---|
   | Host | `smtp.gmail.com` |
   | Port | `465` |
   | Username | the app's Gmail address |
   | Password | the app password |
   | Sender email | the app's Gmail address |
   | Sender name | `Libravio` |

   Then go to Authentication › Rate Limits and set **emails per hour** to about 30 at first. A brand-new Gmail that
   sends a lot at once can be blocked for a while. Raise it towards 100 once it has been sending for a few weeks;
   Gmail allows about 500 a day.
   Then Authentication › Emails › Templates: in **Magic Link** and **Confirm signup**, change the subject and the
   heading from MyBooks to Libravio (`<h2>Your Libravio code</h2>`, as in `docs/social-setup.md` step 2). The sender
   name alone doesn't change the email's text.
   Test it: sign in on the website with an address you own, and the code should arrive from the app's Gmail.
3. **A review mailbox for Google's reviewers.** Create a free Outlook.com address; not a Gmail, which often blocks
   sign-ins from unknown computers. Its password goes only into Play Console (step 8). Then prepare it, so reviewers
   don't get stuck:
   - Add only what Outlook requires: no extra phone number or authenticator. A reviewer signing in from another
     country can't answer a challenge sent to your phone.
   - In Outlook, add the app's Gmail address to **Safe senders** (Settings › Mail › Junk email). Mail from a new
     sender often lands in Junk.
   - Sign in to Libravio once with the review address (website or a test phone) and create its profile, for example
     username `playreview`. Then a reviewer goes straight in, without the username step.

### Play Console

- **Before creating the app**, search for "libravio" in the EU trademark database, [TMview](https://www.tmdn.org/tmview/).
  Look at classes 9 (apps), 41 and 42. If someone holds it for software or books, choose another name before the
  listing exists.

4. **Create app**: name *Libravio*, app, free. Release builds are called Libravio and debug builds "Libravio NG", but
   both have the same app id (`com.mcosta.mybooks.ng`), so **one phone can't have both**. Play won't install over the
   copy installed from this computer, because the two are signed with different keys.
5. **App integrity**: keep *Play App Signing* on. Google keeps the app signing key, and you upload with the upload key.
6. **Internal testing** › Create release:
   - upload the `.aab` (the path you were given, or build it as above and run the bundle check first);
   - add yourself as a tester.
   - **Before installing it from the link on a phone that has Libravio from this computer:** sign in so the library is
     synced, and also export a backup (More › Settings › Backup). Then uninstall that copy: uninstalling deletes the
     phone's library and its ebook files, which the account brings back, except the ebook files. Or test on another
     phone.
   - Install it from the link.
7. **Google Books key**: open App integrity › App signing key certificate and copy its SHA-1.
   - In Google Cloud Console, add it to the Android restriction of the Google Books API key, next to the upload
     key's.
   - Then, in the Play-installed app, scan or type an ISBN. If the book is found, the key works. Without this step,
     Google Books lookups fail in the Play version.
8. **App content** (merge first and wait for the website to update, so the privacy page and the community rules
   are online and show the app's address):
   - Privacy policy: the URL above.
   - **App access**: choose "All or some functionality is restricted" and add one set of instructions:
     - Username: the review mailbox's address. Password: its password.
     - Instructions to paste:
       > The whole library works without an account. An account only adds sync with the website and the optional
       > community. To sign in: in the app, open More › Settings › Join the Libravio community, enter the username
       > above as the email address, open that mailbox at outlook.com with the password above, and type the 6-digit
       > code from the Libravio email (if it isn't in the Inbox, look in Junk). The account already has a profile.
   - Ads: no ads.
   - Advertising ID: no (the app doesn't use it).
   - Content rating: fill in the questionnaire (a reading app; optional user-written reviews visible to friends).
   - Target audience: 13 and over.
   - News app: no. ("Book news" links to other sites' articles; Libravio doesn't publish news.)
   - Government app, financial features, health: no.
   - Child safety (if asked, for example under Social): the standards are the child-safety rule in the community
     rules (the URL below), and the contact is the app's Gmail.
   - User-generated content (if asked): the community rules are at
     https://marioruidacosta.github.io/MyBooksNewGeneration/community-rules.html; people agree to them when they
     create a profile; profiles, shared books with their reviews, and suggestions can be reported and people blocked;
     reports are read and acted on.
   - Data safety: the answers below.
   - Account deletion: the URL above.
9. **Store listing**: the texts in `store-listing/paste/` (English and Portuguese; paste them from there, not from the
   README, which wraps lines), the icon, the feature graphic
   and the seven screenshots in `store-listing/screenshots/`, in their order. The contact email is the app's Gmail.
10. **Closed testing** › Create track:
    - Add the testers: an email list, or a Google Group, of at least 12 people who will keep the app installed for 14
      days.
    - Release the same bundle there.
    - Copy the **opt-in link** into `docs/test.html` (one line, replacing the "email us" paragraph) and send people
      that page.
    - Keep everyone in for the whole 14 days. A tester who leaves can delay the count.
11. **Apply for production** (Dashboard › Apply for production) once 14 days are past. Google asks about the test and
    reviews the app; then release to production.
12. **Each update after that**:
    - a higher `versionCode` (and `versionName`) in `androidApp/build.gradle.kts` (the bundle check reads them
      from there);
    - `./gradlew :androidApp:bundleRelease`, then `python scripts/check-bundle.py`;
    - upload to the track you're on.

## Data safety answers

Data is encrypted in transit: **yes**. Users can request deletion: **yes**, in the app and on the account-deletion page.

**With an account** (optional), everything below is collected, **not shared** with third parties (Supabase hosts it
for the app), and used for app functionality:

| Data type | Collected | Optional | Why | What it is |
|---|---|---|---|---|
| Personal info › Email address | yes | yes | Account management | Sign-in codes |
| Personal info › Name | yes | yes | App functionality, account management | Community display name; the names of people you lend books to |
| Personal info › User IDs | yes | yes | Account management, app functionality | Account id and community username |
| Photos and videos › Photos | yes | yes | App functionality | Cover photos you take; your profile photo |
| App activity › Other user-generated content | yes | yes | App functionality | The library: books, reading status and dates, scores, progress, notes, reviews, quotes, tags, series, loans, reading challenges, bookcases and where each book is, the ebooks you added (file name, format, size, where you are in it, when you last opened it; not the file) and their bookmarks, settings; and what you share in the community: shared books, scores, reviews, suggestions to friends, reports |
| App activity › Other actions | yes | yes | App functionality | Likes, friends, friend requests, blocked people |

**Without an account too**, Google's ML Kit (used by the barcode scanner and by reading text from page photos)
sends Google diagnostics. Google's disclosure (https://developers.google.com/ml-kit/android-data-disclosure) says it
covers device and app information, per-installation identifiers not meant to identify a user or device, performance
and error data, encrypted in transit and not transferred to third parties. Declare it as collected, not shared:

| Data type | Collected | Optional | Why |
|---|---|---|---|
| App info and performance › Diagnostics | yes | no | Analytics |
| Device or other IDs | yes | no | Analytics |

Not collected: location, contacts, financial info, crash logs, web history.

Not stored on the server:
- Ebook files stay on the phone.
- Book lookups send an ISBN, or a title and author, to Google Books, Open Library and the Biblioteca Nacional de
  Portugal, with nothing that identifies the user.
- Barcodes and page photos are read on the phone.

### How this matches the privacy page

Each item the privacy page lists as kept on the server, and the table row it falls under:

| Privacy page | Row |
|---|---|
| books, notes, quotes, reading challenges, bookcases and where each book is on them, bookmarks | Other user-generated content |
| the ebooks you added (not the files) | Other user-generated content |
| loans (including the names of the people you lend books to) | Other user-generated content; Name |
| cover photos | Photos |
| settings | Other user-generated content |
| community: email address | Email address |
| community: username, display name, profile photo, who can see your profile | User IDs; Name; Photos; Other user-generated content |
| Google's ML Kit diagnostics | Diagnostics; Device or other IDs |
| community: each shared book (title, authors, ISBN, cover link, status, score, progress, review) | Other user-generated content |
| community: activity, likes, friends, friend requests, blocked people | Other actions |
| community: suggestions and their notes; reports | Other user-generated content |

## Optional: signed bundles from CI

The Android workflow builds the release bundle on every run. On `main` it also signs it and keeps it as the
`play-bundle` artifact when these repository secrets exist. The app's other secrets are built in from the repository
secrets too: `GOOGLE_BOOKS_API_KEY` is set; `SUPABASE_URL` and `SUPABASE_ANON_KEY` are not yet, so add them first or
the CI bundle has no community (the bundle built on this computer has everything, from `local.properties`).

```sh
base64 -w0 /c/Users/mcosta/.mybooks-keys/mybooks-ng-upload.jks | gh secret set RELEASE_KEYSTORE_BASE64
gh secret set RELEASE_STORE_PASSWORD   # paste the value from local.properties
gh secret set RELEASE_KEY_ALIAS --body upload
gh secret set RELEASE_KEY_PASSWORD     # paste the value from local.properties
```
