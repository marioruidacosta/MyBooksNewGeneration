# Releasing MyBooks on Google Play

MyBooks goes on Google Play for anyone to find and install. The developer account is personal and already paid. A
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
   - Create a new Gmail account for MyBooks; it is the address strangers see. Turn on 2-Step Verification
     (Google Account › Security).
   - Then create an **app password** (Google Account › Security › App passwords, name it "Supabase").
   - Keep the app password in your password manager; it goes only into Supabase.
2. **Sign-in codes through that Gmail.** Supabase › Authentication › Emails › SMTP Settings › enable custom SMTP:

   | Field | Value |
   |---|---|
   | Host | `smtp.gmail.com` |
   | Port | `465` |
   | Username | the app's Gmail address |
   | Password | the app password |
   | Sender email | the app's Gmail address |
   | Sender name | `MyBooks` |

   Then go to Authentication › Rate Limits and set **emails per hour** to about 100. Gmail sends up to about 500 a day.
   Test it: sign in on the website with an address you own, and the code should arrive from the app's Gmail.
3. **A review mailbox for Google's reviewers.** Create a free Outlook.com address; not a Gmail, which often blocks
   sign-ins from unknown computers. Its password goes only into Play Console (step 8).

### Play Console

4. **Create app**: name *MyBooks*, app, free. (Release builds are called MyBooks; debug builds installed from this
   computer stay "MyBooks NG", so the two can be told apart on one phone.)
5. **App integrity**: keep *Play App Signing* on. Google keeps the app signing key, and you upload with the upload key.
6. **Internal testing** › Create release:
   - upload the `.aab` (the path you were given, or build it as above and run the bundle check first);
   - add yourself as a tester and install it from the link.
7. **Google Books key**: open App integrity › App signing key certificate and copy its SHA-1.
   - In Google Cloud Console, add it to the Android restriction of the Google Books API key, next to the upload
     key's.
   - Then, in the Play-installed app, scan or type an ISBN. If the book is found, the key works. Without this step,
     Google Books lookups fail in the Play version.
8. **App content**:
   - Privacy policy: the URL above.
   - **App access**: choose "All or some functionality is restricted" and add one set of instructions:
     - Username: the review mailbox's address. Password: its password.
     - Instructions to paste:
       > The whole library works without an account. An account only adds sync with the website and the optional
       > community. To sign in: in the app, open More › Settings › Join the MyBooks community, enter the username
       > above as the email address, open that mailbox at outlook.com with the password above, and type the 6-digit
       > code from the MyBooks email.
   - Ads: no ads.
   - Content rating: fill in the questionnaire (a reading app; optional user-written reviews visible to friends).
   - Target audience: 13 and over.
   - Data safety: the answers below.
   - Account deletion: the URL above.
9. **Store listing**: the texts in `store-listing/README.md` (English and Portuguese), the icon, the feature graphic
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
    - a higher `versionCode` (and `versionName`) in `androidApp/build.gradle.kts`, and the same numbers in
      `scripts/check-bundle.py`;
    - `./gradlew :androidApp:bundleRelease`, then `python scripts/check-bundle.py`;
    - upload to the track you're on.

## Data safety answers

Data is encrypted in transit: **yes**. Users can request deletion: **yes**, in the app and on the account-deletion page.
Nothing is collected without an account; an account is optional. With one, everything below is collected, **not
shared** with third parties (Supabase hosts it for the app), and used for app functionality:

| Data type | Collected | Optional | Why | What it is |
|---|---|---|---|---|
| Personal info › Email address | yes | yes | Account management | Sign-in codes |
| Personal info › Name | yes | yes | App functionality, account management | Community username and display name; the names of people you lend books to |
| Photos and videos › Photos | yes | yes | App functionality | Cover photos you take; your profile photo |
| App activity › Other user-generated content | yes | yes | App functionality | The library: books, reading status and dates, scores, progress, notes, reviews, quotes, tags, series, loans, reading challenges, bookcases and where each book is, ebook bookmarks; and what you share in the community: shared books, scores, reviews, suggestions to friends, reports |
| App activity › Other actions | yes | yes | App functionality | Likes, friends, friend requests, blocked people |
| App info and performance › Other | yes | yes | App functionality | Settings |

Not collected: location, contacts, financial info, device or other IDs, analytics, crash logs, web history.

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
| loans (including the names of the people you lend books to) | Other user-generated content; Name |
| cover photos | Photos |
| settings | App info and performance › Other |
| community: email address | Email address |
| community: username, display name, profile photo, who can see your profile | Name; Photos; Other user-generated content |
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
