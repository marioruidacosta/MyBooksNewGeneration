# Book clubs

Status: approved by the owner on 2026-12-26. Changed the same day after the first part was in use: a club reads several
books at once, the organiser edits a reading, and the screens have a new design (approved as a mockup). Changed again on
2026-12-27: members vote on suggested books, a club's book opens its details, and clubs have notifications (also a mockup).
Android and the website behave and look the same; iPhone gets clubs through the website.

Points marked **(my call)** were not discussed with the owner. They are here to be checked.

## Why

Friends who already use Libravio want to read a book together: agree on it, see how far each one is, and talk about it
without spoiling it for the slower readers. Today they can only see each other's activity and suggest books one to one.

The clubs are for people who know each other, not for meeting strangers. A club must work with two people.

## Goals

1. A private club, joined only by invitation from the organiser's friends list.
2. The club reads one or more books at once, at most five, each with an optional finish date, and shows how far each
   member is in each of them.
3. Notes tied to a point in the book, with replies, hidden until the reader reaches that point.
4. Every member can suggest books for later. Only the organiser selects a book and starts the reading.

## Non-goals

- Public clubs, a directory of clubs, or an invitation link for people outside the friends list.
- Meeting dates. They may come later.
- A vote that decides: votes advise, and the organiser chooses.
- Live chat, rankings, likes on notes, pictures in notes.
- Comments anywhere else in the community. The 2026-11-08 decision against them stands; notes exist only in clubs.
- Entries about clubs in the community feed. Nobody outside a club learns that it exists.

## Anti-goals

- A spoiler reaching a reader early. Hidden text must never leave the server.
- Progress shown to someone the reader didn't agree to show it to.
- A noisy bell.
- Breaking the installed apps, which know nothing about clubs.

## What people see

### Community

Below the title are two buttons, **People** and **Book clubs**, on both tabs. Book clubs counts the invitations waiting:
"Book clubs (1 waiting)". It opens a page of its own, so that the clubs never push the feed down (the owner's decision,
2026-12-27; at first they were a section on the Friends tab). Back from a club leads to that page, and from there to
Community. The feed has the heading "Feed", like "Friends are reading".

```
<- Community

Book clubs                          [Start a club]
  (A)  Ana invited you to Lisbon Readers
       3 members. They will see your progress on the books the club reads.
       [    Join    ] [  No thanks  ]

  [covers]  The Tuesday Club
            Memorial do Convento, Stoner
            (A)(R)(M) 4 members
  [ ? ]     Sunday readers
            No book being read now
            (A) 1 member
```

With no clubs and no invitations, the page is one line of explanation and the button. Clubs need a community
profile, like the rest of Community.

### Starting a club

A name (1 to 60 characters) and the friends to invite, picked from the friends list. No book is asked for. A club can
be started with nobody invited yet; friends can be invited later **(my call)**.

### The club page, with no book being read

```
<-                                        (menu)
The Tuesday Club
(A)(R)(M) 4 members

            [the owl, reading]
       What shall we read first?
  Start a book now, or suggest one and decide together.
  [           Start a book          ]
  [          Suggest a book         ]

Members
  (A) Ana     Organiser
  (R) Rui     @rui                        (menu)
  (+) Invite friends
```

The menu at the top has **Rename club**, **Leave club** and **Close club**. A member who isn't the organiser only
suggests, and reads "Suggest a book. Ana chooses when to start."

### The club page, while reading

```
Reading now
Members see your progress on these books.

[ cover ]  Memorial do Convento
[       ]  José Saramago
[       ]  Finish by 31 January
[       ]  36 days left
[       ]  Change copy

Where everyone is
          (R)         (You)      (A)
  ===================-------------------
  First page                     The end
  You    47%
  Ana    68%
  Rui    18%
  Marta  Not opened yet
[ Hide list ]            [ Edit reading ]

  ... a card like this for each other book ...

[ Start another book ]   [ Suggest a book ]

Suggested books
  [cover]  Stoner                         >
           John Williams
           Suggested by Rui
  [   Like 3   |   Don't like 1   ]

Read together
  [cover] [cover] [cover]
  ======= a shelf =======
  Nov 2026 Oct 2026 Sep 2026

Members
```

- One card for each book, in the order they started. With one book the list of members is open; with several it opens
  when asked, and says until then who hasn't started.
- **Suggested books** and **Read together** are shown only when there is something in them.
- **Choosing a book** ("Start another book", "Suggest a book", "Choose my copy"): the reader's books with their
  library's own covers, 30 at a time with "Show more", ordered by title, author (surname) or publisher. Ordered by
  publisher, each book also says its publisher; books without an author or publisher come last.
- A book chosen from the library whose cover is a private photo goes to the club with a shared copy of it, as shared
  books do in Community. It is made only when the book is suggested or started. All books go without their photo while
  "Share my reading activity" is off, and books already in a club aren't changed. Marking a book "Don't share", or
  deleting it, removes its shared copy.
- **A "Don't share" book with a cover photo:** suggesting it or starting it asks first. The sheet says "This book is
  marked "Don't share"." and has a switch, "Show its cover to the club", on at first. On, a shared copy of the photo is
  made and sent; off, the book goes without its cover. Nothing else changes: the book stays out of the feed.
- That copy is removed once no club shows it: the book was taken off the list, or its reader left the club or the club
  was closed. The library notes, in a synced setting (`club_cover.<book id>`), which clubs a cover was shown to, and the
  app checks it when the clubs or a club's page load. A finished book keeps its cover on the "Read together" shelf.
- A book added to the library from a friend's or the club's book keeps the cover it came with when it is suggested or
  started in turn.
- **Back** from a book opened in a club goes to that club, and from one opened in the feed to Community, and says so.
- Notes come with the second pull request, inside the card of their book.

### Suggesting, voting and starting

- **Suggest a book:** from the member's own library or from Libravio's existing search, so nobody has to own a book to
  suggest it. The same book is listed once. Whoever suggested it, or the organiser, can remove it, in its details.
- **Voting:** a member likes or doesn't like a suggested book, on its card or in its details. The chosen half is filled,
  and tapping it again takes the vote back. Everyone sees the two totals, never who voted. The organiser and whoever
  suggested the book see the totals without voting. A vote only advises. Votes of people who left the club don't count,
  and a book put off with **Read it later** still has its votes.
- **Book details:** tapping any of the club's books (suggested, being read or read together) opens a sheet with its cover,
  title, authors, pages and description, and who suggested it, until when the club reads it, or when it was read. There
  a member votes, the organiser starts the reading, and whoever may do so removes the suggestion. A book that isn't in
  the reader's library can be added as **To read** or **To buy**; one that is says so, with its shelf and **Open**.
- **Start reading** (organiser only): beside each suggestion, or with any other book from the organiser's library. It
  asks for an optional finish date. Suggesting never starts anything.
- The other books being read go on. The started suggestion leaves the list. A sixth book can't be started: the page says
  that five is the most at a time.
- **Edit reading** (organiser only), on the book's card: change or remove the finish date, **Finish reading** (the book
  goes to the "Read together" shelf) or **Read it later** (it goes back to "Suggested books", without its date). The
  last two ask first. The book itself can't be changed. The date is only shown: nothing happens when it passes.
- Nobody has to read every book. In one they don't read, a member simply shows as not started.

### Progress

- It comes from the member's own library. Nothing is entered in the club.
- The app finds the member's copy with the matching the add screens already use. If there is none, the page offers
  **Add to my library** (as To read) and **Choose my copy**, for another edition the app didn't recognise.
- A member's progress appears once they have opened the club after the reading started. They have then seen the line
  "Members see your progress on these books". Until then the others read "Not opened yet" **(my call)**.
- A book marked "Don't share this book" stays hidden from the club until the member taps **Show my progress** there
  **(my call)**. Until then the others read "Not shown". The setting itself does not change.
- Community sharing turned off does not hide club progress: joining the club is a separate consent, given in writing on
  the invitation.
- What is shown: *Not started* (To read or To buy), a percentage (Reading), *Reading* when the percentage is unknown,
  *Finished*, *Stopped at 40%* (Did not finish), *Not started* again if the copy is deleted. Nothing else from the library: no score, private note or date.
- Only the progress in books being read is shown. For books already read it is used to open notes and never displayed.
- Leaving the club, or being removed, stops it at once.

### Notes and replies

- A note has up to 1000 characters and a point in the book, as a percentage, because members read different editions. It
  starts at the writer's current progress and can be moved back, never ahead.
- A reader sees a note when their progress is at or past its point. They always see their own.
- Notes ahead are only counted, with the points where they open. Their writer and text are not shown.
- Read opens every note. A member who marked the book Did not finish keeps what they had reached, and gets
  **Show all notes**, which asks first.
- If a reader corrects their progress downwards, later notes hide again **(my call)**.
- If the percentage is unknown (a page number but no page count), the page asks the reader to set it **(my call)**.
- Replies are one level deep, up to 1000 characters, and open together with their note.
- Notes are listed in the order of the book, replies in the order they were written **(my call)**.
- Writers edit or delete their own notes and replies; an edited one says "edited". The organiser can delete any.
  Deleting a note deletes its replies, after a confirmation.
- Notes stay open for reading and writing in the books on the "Read together" shelf, with the same rule about points.

### Members

- The person who starts the club is the organiser: invites, removes members, chooses and starts books, changes the date
  and the club's name, deletes notes, closes the club.
- At most 15 people, open invitations included. A person can be in up to 20 clubs **(my call)**.
- Anyone can leave. If the organiser leaves or deletes their account, the longest-standing member becomes the organiser.
  With no members left, the club is deleted.
- Someone who leaves keeps their notes in the club unless they tick **Delete my notes too** when leaving **(my call)**.
- **Close club** deletes the club and all its notes for everyone, after a confirmation that says so **(my call)**.
- To solve with the notes: a book put off with **Read it later** is a suggestion again, and removing that suggestion, or
  deleting the organiser's account, would delete everyone's notes on it. Both must keep them, or ask first.
- A declined invitation disappears. The organiser can invite the same friend again after 30 days **(my call)**.
- Ending a friendship doesn't remove anyone from a club **(my call)**.

### Blocking and reporting

- Two members who block each other don't see each other's progress, notes or replies. Both stay in the club. A
  suggestion from the blocked person shows without a name, and nothing the blocked person does is announced. Votes count
  in the totals all the same, as nobody is named.
- Any member can report a note or a reply. The report keeps its text, as reports of suggestions do.

### Notifications

In the bell of both apps, and as notifications on an Android phone:

| When | In the bell (example) | On the phone, under the club's name | Opens |
|---|---|---|---|
| An invitation arrives | Ana invited you to The Tuesday Club | Ana invited you to this book club | Book clubs |
| A member suggests a book | Rui suggested Stoner in The Tuesday Club | Rui suggested Stoner | the club |
| A reading starts | The Tuesday Club started Memorial do Convento | The club started Memorial do Convento | the club |
| Notes or replies have opened for this reader (with the notes) | 3 new notes are open to you in The Tuesday Club | to decide | the club |

- Nobody is told of what they did themselves, or of what happened before they joined.
- While the website or the app is on the screen, the bell looks every five minutes (the owner's decision). With the
  Android app closed, a check runs every 15 minutes, the shortest Android allows, and later when the phone is saving
  battery. The website tells nothing while it is closed. Immediate notifications would need Google's push service
  (Firebase); they can follow if 15 minutes turns out to be too slow.
- One switch in Settings › Phone notifications, **Book clubs**, on by default. It stops the phone notifications, not the
  bell.
- The notes' row is one per club and day. A note is new to a reader when they can read it, didn't write it, and it was
  written, or its point was reached, after their last visit to the club. Hidden notes are never announced.

## Approaches

Where a member's progress comes from:

1. **The member's own library (chosen by the owner).** It is already saved in the account, so the club is right without
   extra work. Each member needs a copy in their library.
2. **Entered by hand in the club.** Simplest, but the same thing would be updated twice, and forgotten progress would
   open notes late.
3. **What friends already see in Community.** Reuses what exists, but fails for people who don't share, and for members
   who aren't friends with each other.

Where hidden notes are filtered: on the server **(my call)**. Filtering in the apps would be less work, but the text
would be on the reader's device.

## How it is built

### Database: one migration, applied by the owner before the merge

New tables, closed to direct access and used only through security-definer functions, as `book_suggestions` is:

| Table | Holds |
|---|---|
| `clubs` | id, name, organiser, created |
| `club_members` | club, person, invited or joined, dates |
| `club_books` | club; its own copy of title, authors, ISBN, cover, pages and blurb; suggested, reading or earlier; who suggested it; finish date; started and ended |
| `club_votes` | suggested book, person, whether they like it |
| `club_readers` | club book, person, the id of their library copy, whether they chose to show an excluded book, whether they chose to see all notes, and up to when and which point they have seen notes |
| `club_notes` | club book, writer, the note it replies to, percentage, text, created, edited |

Rules the database enforces:

- At most five books in reading per club, and each book once among those suggested or being read, by the book key
  `suggest_book` uses.
- Only the organiser's friends can be invited, and nobody blocked either way.
- Every function checks that the caller is a joined member. A person who was only invited sees the club's name, who
  invited them and how many members it has.
- Progress is read from `library_books` for the caller's or member's linked copy only. The function checks that the copy
  belongs to that member and is not deleted. The percentage follows the same rule as `progressOf` in the apps.
- A note's text and writer are returned only when the caller has reached its point. Otherwise only its percentage is.
- A new note's point can't be ahead of the writer's progress.
- Only a joined member who neither organises the club nor suggested the book can vote on it, once. The answers have the totals
  and the reader's own vote, never anyone else's.
- At most 50 open suggestions per club, and 100 notes and replies per person per day **(my call)**.
- Deleting an account removes its memberships, notes and suggestions. The organiser's place passes on in the same step.

Installed apps are unaffected: no existing function, table or feed kind changes its answer.

A second migration lets a club read several books. The app version from the first pull request keeps working with it:
it shows the book started last. A third adds the votes and the news the notifications are made from; both earlier app
versions keep working with it.

### Apps

- **Website:** a `web/src/clubs/` folder, with its own operations beside the community ones. **Android:** the same split
  in the shared code, under `social` and `ui/social`.
- The apps send pending library changes before asking for a club page, so that the reader's latest progress counts.
- Clubs need a connection. Without one the page says so and offers to try again; nothing is stored on the device.
- Reused as they are: the friends picker, book search, library matching, avatars, covers, the report dialog, the bell.

### Pages that must change with it

- **Privacy page:** what a club stores, who sees progress and notes, and what happens on leaving and on deleting the
  account.
- **Community rules** (English and Portuguese): notes and replies in clubs are covered, and how to report them.
- **README** and the Play release notes: one line each.

## Order of work

Two parts **(my call)**, so that each can be checked:

1. The whole migration; clubs, invitations, members, suggestions, starting a book, and progress. Followed by the new
   design with several books at once, the clubs' own page, and votes with book details and notifications, each in a pull
   request of its own.
2. Notes, replies, reporting them, and their notifications.

The owner sees pictures in every theme, on Android and the website, before each push.

## How we check it

- **Database tests:** each rule above. Most important: a reader below a note's point, an invited person, a stranger, a
  removed member and a blocked member never receive its text; progress never comes from another book or another
  person's copy.
- **App tests on both sides:** the same cases with the same expected texts.
- **By hand, with two accounts:** start a club without a book, invite, join, suggest, start, move progress past a note,
  reply, leave.
- **In real use (my call):** the owner's first club finishes one book, and at least half of its members have written a
  note or a reply. If they read but don't write, notes need rethinking before meetings are added.

## Left to the builder

Names of functions and files, the exact wording of confirmations, and icons, as long as both apps match.
