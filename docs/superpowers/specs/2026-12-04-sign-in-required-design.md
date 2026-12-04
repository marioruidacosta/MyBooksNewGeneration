# Sign-in required on Android (and the iPhone shell)

Status: approved shape 2026-12-04; this document is the design.

## Intent

Libravio on Android must behave like the website: nobody uses it without an account. When the app opens and no
account is signed in, the only thing on screen is the sign-in screen. The user's reason: every book should belong to an
account and reach the server; a library that lives only on one phone, unsynced, is what they don't want.

Offline use stays. A signed-in account keeps working on the phone with no connection, for as long as needed, and every
change made offline is sent to the server when the connection returns (this already works: `LibrarySync` queues
changes in the account's database and pushes them on start, on each change and on `connectivityRestored`).

## Goals

- No screen of the app (library, book pages, reader, quotes, settings, statistics, widget content) is reachable
  without a signed-in account.
- Signed in once, the app works offline indefinitely with the account's library on the phone; sync catches up later.
- The no-account library goes away: no way to create, see or add to it.
- Public texts say the truth: an account is required.

## Non-goals

- No change to the website (it already requires sign-in), to the server, or to sync itself.
- No change to the community: the community profile stays optional after sign-in ("Create profile" as today).
- No password or social sign-in: the email code stays the only way.

## Anti-goals (a failure even if it "works")

- Books lost from a signed-in account's library: on sign-out, on an expired session, or on the upgrade.
- The sign-in screen flashing at every launch while the stored session loads, or appearing offline because a token
  expired and can't be refreshed without a network.
- Any back door into a library while signed out: an opened or shared ebook file, the widget, a notification, the back
  button from the sign-in screen.

## Decisions (the user's)

- Sign-in is required; no anonymous use at all.
- Offline use with the account's on-phone data, syncing when back online.
- The 7-day idle sign-out stays, but runs only when online (never locks the user out offline).
- The books in the phone's no-account library may be deleted (the user's own phone has 0 there; all 343 are in the
  account). No move, no question.
- The listing, privacy policy and Data safety answers change to "account required"; Google's reviewers need a way in.

## Approaches

1. **Chosen: remove the no-account mode and gate the whole app on the session**, as the website does (its routes
   redirect to `/sign-in` without a session). One gate at the app's root decides between "sign-in screen" and "the
   app"; the code paths that only exist for the no-account library are deleted.
2. Keep the no-account library but hide it. Rejected: code that can never run, and a place where books could sit
   unsynced, which is what the user wants gone.
3. Gate each screen separately. Rejected: every new screen would have to remember it; one root gate can't be
   forgotten.

## The design

**The gate.** At the root of the app (above `MyBooksNavHost`), from `AuthService.session`:
- `Loading`: the launch intro / blank paper, never the sign-in screen (no flash while the stored session loads).
- `SignedIn`: the app, on that account's library.
- `SignedOut`: the sign-in screen alone (email, then code), full screen, with no back arrow into the app. Back leaves
  the app. When the account's library was waiting for "sign in again" (the server rejected the session, its changes
  queued), the screen shows the existing notice "Sign in again to sync".

Offline stays signed in: `SupabaseSocial` already maps `RefreshFailure` (expired token, no network) to `SignedIn` when
a stored session exists. The gate must rely on exactly that and never on a network check.

**Session ends without the user asking** (revoked, refresh rejected online): the gate shows the sign-in screen; the
account's library stays on the phone with its queue (as today in `LibrarySessions`). Signing in again with the same
account continues where it was; another account gets its own library, and the first one's stays hidden for its owner.
This replaces `SessionExpiredDialog` (a dialog over a usable library no longer fits).

**The 7-day idle sign-out** (`IdleSession`; the user's choice, A): it stays, but only ends the session when the phone
is online. After 7 days without opening the app, the sign-out (here and on the server, the library kept on the phone)
waits for the first moment the server can be reached, so the user can sign straight back in; offline it never ends
the session, and the gate never shows the sign-in screen offline because of it. Its tests change with it.

**Sign out** (Account screen, as today with "Keep" or "Remove"): sync stops, the session ends, the gate shows the
sign-in screen. "Keep" leaves the account's library on the phone for its next sign-in; "Remove" deletes it, with the
existing warning when changes haven't reached the server (`prepareSignOut`).

**Delete account**: the account and its library on the phone are deleted (no move anywhere: `OnSignOut.MOVE_TO_PHONE`
and `Libraries.moveToPhoneAndRemove` / `retryMovesToPhone` go). The confirmation offers "Save a backup first", which
runs the existing backup export (`libravio-backup-….zip`), before deleting.

**The no-account library on upgrade**: on the first start of this version, the no-account library's database and
folders are deleted, whatever they hold, and never created again. Moves to the phone left pending by an older version
(`pendingMoves`) are dropped; those account libraries are deleted too (their accounts no longer exist on the server).
Not while an older upgrade is unfinished (my call): until `LibraryUpgrade` has copied `mybooks.db` into a signed-in
account's library (`Libraries.awaitUpgrade` still pending), that file is the account's books, not the no-account
library, and is left alone; the deletion runs at the first start after the upgrade has finished.

**Removed with it**: `AddBooksOffer`, `offerPhoneBooks`, `addPhoneBooks`, `phoneBooks`, `notNow`,
`AddPhoneBooksDialog`, the Settings entry that adds the phone's books, and the first-sign-in wait for that question
(`beforeSync`). The Settings row "Join the Libravio community" becomes the account row ("Your account"), since one is
always signed in.

**Back doors**:
- Opening or sharing an ebook file (`VIEW` / `SEND` in `AndroidManifest.xml`) while signed out: the sign-in screen
  first; the file waits while the app runs and is added once signed in. (My call: the user opened it on purpose.)
- The home-screen widget while signed out: shows "Sign in to Libravio" and opens the app; no books from any library.
- Notifications that open a screen go through the gate like a launch.

**A build without server settings** (blank `SUPABASE_URL` / `SUPABASE_ANON_KEY`; my call): a release build fails
at build time; any other build shows a blocking "This build has no server settings" screen instead of the app. Tests
use a fake signed-in session by default (the test harness), not the real client.

**The iPhone shell** shares this code (`commonMain`), so it gets the same gate; the iPhone in daily use is the
website, which already requires sign-in.

**Public texts** (Libravio everywhere):
- `store-listing` (README, source, `paste/en-*`, `paste/pt-*`): "works without an account" and "(optional)" go; the
  account is required and keeps the library on all devices. Limits checked by the existing listing script.
- `docs/privacy.html`: the Android app requires an account; what is stored on the server is the library, as described.
- `docs/play-release.md`: Data safety answers say the data is collected for the account, which is required (not
  optional); App access says all functionality needs sign-in and gives the review mailbox's instructions (the review
  mailbox step already exists); the store texts it quotes change with the listing.
- `scripts/check-public-pages.py` flags "without an account" and "optional" next to "account" on the pages and the
  paste files, so the old promise can't come back.

## Constraints

- Kotlin Multiplatform, Compose Multiplatform 1.12, Room; tests are Robolectric (`androidHostTest`,
  `androidApp/src/test`) plus `commonTest`. The test harness needs a signed-in fake session by default; tests of the
  no-account flows are deleted with them, and new tests cover the gate.
- The app id stays `com.mcosta.mybooks.ng`; the next bundle is a higher versionCode than 5.
- Never weaken TLS, never use the service_role key, secrets stay where they are.
- The user's own phone: back up the databases before installing (the install script does), and count the books before
  and after.

## Left to the builder

- Where exactly the gate sits and how `Libraries` starts with no library open while signed out (an empty placeholder
  is acceptable only if nothing can be written to it and it is never shown).
- The wording of the widget's signed-out text and the delete-account backup button, within the app's voice.
- The test names.
