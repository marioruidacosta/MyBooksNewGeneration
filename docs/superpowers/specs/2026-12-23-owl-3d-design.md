# The owl in 3D, with movement

Date: 2026-12-23. Status: approved by the owner.

## Why

The owner wants Libravio's owls in 3D, and moving. The owl is the app's face: it is the icon, it opens the app, and it
sits on every empty screen. A sample was approved on 2026-12-23: the owl's face as a real 3D model, with dark ears, and
three movements (blink, look around, goal hop). Its source is in `art/owl/reference/3d-sample/`.

## Goals

- The same owl as today, in 3D: same shape, colours and glasses.
- Both owls (the face and the reading owl), plain and in all 18 seasonal outfits.
- Movement in a few chosen places, the same on Android and the website.
- The owner sees every new picture before it goes into an app.

## Non-goals

- No change to the 18 occasions, their dates or their greetings.
- No live 3D in the apps, and no owl to drag or turn.
- No sound.
- No constant movement next to things people are reading or using.

## Approaches considered

- **A real 3D model, with movements as clips made in advance (chosen).** Every picture comes from one model, so the
  outfits match and both apps look identical. It works on older phones. Costs: a bigger Android app, and a new clip for
  each new movement.
- Live 3D in the apps. The owl could be turned by hand, but Android would need its own 3D engine and the two apps could
  look different.
- Today's drawing with shading added. Lightest and quickest, but it can't turn its head.

## Design

### Where each owl appears

| Place | Owl | Movement |
|---|---|---|
| Opening the app (Android and website) | Face, dressed for the day | Turns to you, then blinks, while the name rises |
| Sign-in | Reading owl, dressed for the day | Turns a page, blinks |
| Empty Library, empty Quotes | Reading owl, plain | Turns a page, blinks |
| A completed challenge, at the top of its page (new) | Face, plain, beside "Challenge complete!" | Hops once |
| Top bar, and the public website's heading | Face, dressed for the day | None |
| App icon (Android, installed website, iPhone, store) | Face, plain, on teal | None: phones only allow a still picture |

These stay flat, as today:

- the browser tab icon, where 3D detail is lost at 16 px
- the one-colour Android icon and the notification icon, which Android requires to be flat

The hop belongs to any completed challenge, for a year or with dates, archived ones included:

```
  2026 Reading Challenge
  24 of 24 books
  ████████████████████ 100%
  [owl]  Challenge complete!
```

### How it moves

- The opening keeps its length (2.5 seconds). The owl's movement fits inside it, and a tap still skips it.
- The reading owl plays when the screen opens, then twice more with a pause of about 6 seconds, then rests. It never
  loops for ever.
- The hop plays once each time the page opens on a completed challenge.
- With animations turned off on the device, every owl is a still picture.
- Every clip starts and ends on the owl's still picture, so there is no jump when it begins or stops.
- While a clip loads, or if it can't be loaded, the still picture shows. If an outfit can't be loaded, the plain owl
  shows. On the website it also stands in for an outfit that takes more than a second, until that arrives.
- Screen readers skip the owl, as today. "Challenge complete!" is still read as text.

### The seasonal outfits

Each of the 18 outfits is modelled in 3D as the same thing it is today: the Santa hat, the crown, the carnival mask,
the painted egg, the scarf, the flowers and butterfly, the sunglasses, the leaves, the party hat, the carnation, the
hard hat and hammer, the monstrance, the Portuguese flag scarf, the crown of stars, the flag sash, the candle, the
royal crown and the blue mantle.

- Hats sit on the head and move with it. Sunglasses hide the eyes, so the summer owl nods instead of blinking.
- Things floating around the owl today (snowflakes, confetti, fireworks, the sun) stay beside it, in 3D, and don't move.
- The reading owl keeps its book clear: where a face outfit would cover the book, it is placed as it is today.

### Size

- Android: the pictures and clips add about 5 MB (an estimate from the sample), and never more than 6 MB. If the real
  files come out larger, the clips get fewer frames; the pictures don't lose quality.
- Website: only the owl needed that day is downloaded, at most 200 KB a clip, and never before the page itself is
  usable. The plain still owls are kept for offline use. The app's code also gets about 100 KB smaller (before
  compression), because today's drawings are inside it.

### How the pictures are made

- One model file in `art/owl/` holds the owl, its outfits and its movements. A script draws every picture and clip from
  it, as `scripts/build-owl.py` does for today's drawings. The 3D library is used only by that script and is never
  shipped in an app.
- The finished pictures are stored in the repo. The automatic check can't redraw 3D pictures (different computers draw
  them slightly differently), so it confirms instead that the pictures belong to the current model file and that the
  icon fits inside Android's and the website's safe areas.
- The flat drawing stays as the source of the three flat icons. The flat seasonal drawings leave the apps.

## Order of work

Two parts, each with its own pull request:

1. **Pictures.** Model the reading owl and the 18 outfits, and show the owner all 38 pictures on one page. After an OK,
   they replace today's owls and the icons in both apps and on the public website.
2. **Movement.** Make the clips, show them, then add them to the opening, the sign-in, the empty screens and completed
   challenges.

The store listing's icon is made in part 1, but the owner uploads it to Google Play.

## Checks

- Every owl on a light, a sepia and a dark theme, at the sizes each app uses, before the owner sees it.
- No clip frame cut off at its edge, and first and last frames equal to the still picture.
- Tests: animations off shows a still owl; a clip that fails to load leaves the still picture; the reading owl stops
  after three plays; the owl appears on completed challenges only.
- The date rule's existing tests don't change.

## Builder's calls, for the owner to check

- The completed-challenge owl is plain, not dressed for the day. Dressing it would add 18 more clips.
- The top bar's owl is 3D but still.
- The reading owl rests after three plays.
