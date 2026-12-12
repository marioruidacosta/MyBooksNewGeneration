# Setting up the Libravio community (Supabase)

The community features (accounts, friends, requests, block and report) run on a free
[Supabase](https://supabase.com) project. Until it's configured, the app hides them and behaves
exactly as before.

All the rules (who can see what, who can accept a request, blocking, account deletion) are in
`supabase/migrations/`. They're tested automatically by the **Supabase** GitHub workflow
(`supabase/tests/`).

## 1. Create the project

1. Sign up at <https://supabase.com> and create a **New project**:
   - Name: `mybooks`
   - Region: **West EU (Frankfurt)**, or the one nearest to your users
   - Database password: generate one and keep it in a password manager (you need it in step 3)
2. When it's ready, open **Project Settings → API** and note:
   - **Project URL** (e.g. `https://abcdefgh.supabase.co`)
   - **anon public** key (a long `eyJ…` string). It's meant to be built into apps; the database
     rules protect the data.
   - Never use or share the **service_role** key.

## 2. Turn on sign-in with an email code

1. **Authentication → Sign In / Providers → Email**: keep **Email** enabled and turn **Confirm email** on.
2. **Authentication → Emails → Templates → Magic Link**: replace the body so it shows the code,
   for example:

   ```html
   <h2>Your Libravio code</h2>
   <p>Enter this code in the app: <strong>{{ .Token }}</strong></p>
   <p>It expires in one hour. If you didn't ask for it, ignore this email.</p>
   ```

   Do the same for the **Confirm signup** template, which is used the first time someone signs in.
3. **Authentication → Sign In / Providers → Email**: leave **Email OTP Length** at **6**. The app
   expects exactly 6 digits, so another length makes sign-in impossible.
4. **Authentication → URL Configuration**: the Site URL can stay as it is; the app doesn't use links.

## 3. Create the tables and rules

From the MyBooks folder on your PC (Node.js is already in `C:\Users\mcosta\devtools`):

```powershell
cd C:\Users\mcosta\GIT\MyBooks             # must run here: db push sends supabase\migrations from the current folder
$env:Path = "C:\Users\mcosta\devtools\node-v18.20.8-win-x64;$env:Path"
# The company network (Zscaler) inspects HTTPS; this makes the CLI trust the same certificates
# as Windows and the browser. Without it: "failed to execute http request: Transport error".
$env:NODE_USE_SYSTEM_CA = "1"
npx supabase login                         # opens the browser once
npx supabase link --project-ref abcdefgh   # the part of your Project URL before .supabase.co
npx supabase db push --remote              # asks for the database password from step 1
```

`db push` applies everything in `supabase/migrations/`. Since Supabase CLI v3, `db push` targets the local
database unless you add `--remote`; without it you get `connect ECONNREFUSED 127.0.0.1:54322`. Run it again whenever a new migration is
added.

### 3b. Activity feed (social part 2)

Part 2 adds `supabase/migrations/2026110200_social_part2.sql` (shared books, the activity feed and
likes). Apply it once, the same way:

```powershell
cd C:\Users\mcosta\GIT\MyBooks
$env:Path = "C:\Users\mcosta\devtools\node-v18.20.8-win-x64;$env:Path"
$env:NODE_USE_SYSTEM_CA = "1"
npx supabase db push --remote              # lists 2026110200_social_part2.sql; answer Y
```

Until it's applied, the Activity screen shows an error and book changes simply wait on the phone;
they're uploaded as soon as the server has the new functions.

### 3c. Community feed, evolved

`supabase/migrations/2026110800_community_feed.sql` adds each shared book's blurb, page count and current
page, and the "Friends are reading" and "Friends who have this book" functions. It lives in this repository
(MyBooksNewGeneration), so push from here. **From now on, push migrations only from MyBooksNewGeneration:** the
MyBooks folder doesn't have this migration, and `db push` there would refuse once the server has it.

```powershell
cd C:\Users\mcosta\GIT\MyBooksNewGeneration
$env:Path = "C:\Users\mcosta\devtools\node-v22.23.4-win-x64;$env:Path"
$env:NODE_USE_SYSTEM_CA = "1"
npx supabase link --project-ref abcdefgh   # once per folder; the part of your Project URL before .supabase.co
npx supabase db push --remote              # lists 2026110800_community_feed.sql; answer Y
```

Until it's applied the app works as before: cards have no blurb or pages, and the new sections stay hidden.

### 3d. BookNerd friend suggestions

`supabase/migrations/2026110900_suggested_readers.sql` adds `suggested_readers()`, which BookNerd uses to suggest
readers with similar taste and friends of friends. Apply it like 3c: `npx supabase db push --remote` from
MyBooksNewGeneration, or, on a network that resets database connections, paste the file into the SQL Editor, run it,
then record it:

```sql
insert into supabase_migrations.schema_migrations (version, name, statements)
values ('2026110900', 'suggested_readers', array[]::text[]);
```

Until it's applied, BookNerd says it couldn't reach the community when asked for friends; books and abstracts work.

### 3e. Library sync

`supabase/migrations/2026111000_library_sync.sql` adds the private library tables (books, quotes, challenges, ebooks,
bookmarks, preferences), the functions the phone's cloud sync calls (`sync_push`, `sync_pull`, and `merge_library` for
a device's first sign-in), the private `covers` Storage bucket for the cover photos you take (2 MB JPEGs, each user's own
folder only), and the Realtime ping that tells your other devices to pull. Apply it like 3d:
`npx supabase db push --remote` from MyBooksNewGeneration, or, on a network that resets database connections, paste the
file into the SQL Editor, run it, then record it:

```sql
insert into supabase_migrations.schema_migrations (version, name, statements)
values ('2026111000', 'library_sync', array[]::text[]);
```

Apply it before installing a build with library sync: until it's applied, every signed-in user sees "Couldn't sync" in
Settings → Account (the library itself stays on the phone and keeps working).

Then check the rollout:

1. Realtime's `send` function exists (the pings use it; without it devices only catch up when the app comes to the
   foreground or on pull-to-refresh):

   ```sql
   select proname from pg_proc where proname = 'send' and pronamespace = 'realtime'::regnamespace;
   ```

   One row means it's there.
2. With the app open and signed in to the same account on two devices, change a book on device A (a rating, say):
   device B shows the change within a few seconds, without being touched.

### 3f. One library per account on each phone

Each account has its own library on each phone, apart from the phone's own books (the library you see when nobody is
signed in):

- Signing in switches to that account's library; signing out shows the phone's own library.
- At sign-out, Keep and Remove act only on that account's library on this phone. Other accounts' libraries, and the
  phone's own, are never touched.
- The first time an account signs in on a phone, the app asks whether to add the phone's own books to it. "Not now"
  leaves them where they are; "Add this phone's books" in Settings → Account asks again.
- If an account's library can't be opened, the phone's own library is shown, with "Couldn't open your library. Try
  signing in again." in Settings → Account. Nothing is deleted.

## 4. Give the apps the URL and key

- **Android** (your PC): add to `local.properties`, then rebuild:

  ```properties
  SUPABASE_URL=https://abcdefgh.supabase.co
  SUPABASE_ANON_KEY=eyJ...
  ```

- **iPhone** (cloud build): on GitHub → *Settings → Secrets and variables → Actions*, add the
  secrets `SUPABASE_URL` and `SUPABASE_ANON_KEY` with the same values.

After that, the **Friends** icon appears in the library's top bar, and **Settings** shows
*Join the Libravio community*.

## 5. Before opening it to everyone

- **Email sending**: Supabase's built-in email sends only a few messages per hour, which is fine
  for testing with friends. For a public launch, send the codes through Brevo (**Authentication → Emails →
  SMTP Settings**, `smtp-relay.brevo.com`, port 587, an SMTP key): free, 300 a day. Libravio did so from
  2026-12-12, after Google locked the app's Gmail (now retired) for sending them through `smtp.gmail.com`. Without a domain
  of your own, Brevo sends a Gmail sender from its own domain. The steps are in
  [play-release.md](play-release.md#before-play-email).
- **Privacy policy**: both app stores require a public page saying what you store (email,
  username, name, photo, friendships, reports) and how to delete it (Settings → Account →
  Delete account in the app).
- **Reports**: read them in **Table Editor → reports** at least every few days (the community rules say reports
  are read "usually within a few days"). To act on one, block or delete the user from **Authentication → Users**.
  Anything that sexualises, exploits or endangers children: delete the account and report it to the authorities
  (in Portugal, the Polícia Judiciária), as the rules promise.

## 6. The website

The website (`web/`) is published at https://marioruidacosta.github.io/MyBooksNewGeneration/app/ by
`.github/workflows/web-pages.yml`, which also republishes the `docs/` pages at the site root unchanged. Do these
steps **in this order**:

1. **Set the Supabase secret** `GOOGLE_BOOKS_API_KEY` (the same key as in `local.properties`) for the book search:

   ```bash
   supabase secrets set GOOGLE_BOOKS_API_KEY=<your Google Books key>
   ```

2. **Deploy the `lookup` function**: `supabase functions deploy lookup`.
3. **Apply the migration** `2026111600_my_shared_book_ids.sql` (`supabase db push`). Do this before the site goes
   live: without it, nothing the website shares gets published.
4. **Set the repository variables** `VITE_SUPABASE_URL` and `VITE_SUPABASE_ANON_KEY`, in GitHub under
   *Settings → Secrets and variables → Actions → Variables* (variables, not secrets: they end up in the page anyway).
5. **Switch Pages' source** in *Settings → Pages → Build and deployment* from "Deploy from a branch" to
   "GitHub Actions". Then run **Web Pages** from the Actions tab (or push to `main`). The first run republishes the
   docs pages unchanged, including `privacy.html` and `delete-account.html`.

The anon key is public by design: it ships in the website and the apps, and the row-level security rules are what
protect the data. The `service_role` key is never used by the website, the apps or the workflow; never put it in a
variable or in the repository. Never write a real key in these docs.

**Book news.** The same workflow runs every 3 hours (at :15 past) and builds `news/news.json` from public RSS and Atom
feeds (`web/scripts/news/feeds.ts` lists them). It keeps 30 days of headlines, short summaries and links (at most 120 Portuguese and 120 English stories, newest first, so a busy
feed in one language cannot push out the other), and merges
with the file that is live, so a bad run never empties it. Every 3 hours, because the busy general feeds (Expresso, Observador, SAPO Mag) only hold a few hours of items; each run keeps what the earlier ones caught. It publishes `news.json` and the hand-kept `events.json`
at `https://marioruidacosta.github.io/MyBooksNewGeneration/news/`. It needs no key or setting. To run it by hand from
`web/`: `npm run news -- --out <folder>`.

GitHub pauses scheduled workflows after 60 days without repository activity, so the news stops refreshing on a quiet
repository. To start it again, open **Actions**, then **Web Pages**, then press **Enable workflow**. If the live
`news.json` cannot be read (anything but "not found", after three tries), the job stops and the old site stays, rather than overwriting
30 days of news. That failing news step also blocks a push deploy: a website or app change pushed at that moment is not
published either, until the run is repeated. To repeat it, open **Actions**, then **Web Pages**, open the failed run and press
**Re-run** (**Re-run failed jobs**, or **Re-run all jobs**).
