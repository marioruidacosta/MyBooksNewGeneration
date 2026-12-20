# Brainshelf look setting, and Brainshelf arcade and Books Quiz on Android: design

Status: approved by the owner on 2026-12-20 (direction, bold tiles, website too, default Arcade). It builds on
`2026-12-20-brainshelf-arcade-and-quiz-design.md` (the "arcade spec"), which is live on the website (PR #134).
Everything that spec says about games, rules, the quiz and motion still holds; this document only adds a second look,
the setting that picks between them, and the Android port.

## Why

The arcade look is always dark, whatever Libravio theme the person chose. On a light theme (Paper, Sepia, Ink,
Ocean, Classic light) Brainshelf then sits as a dark block between Libravio's light header and light bottom bar. The
owner likes the arcade, but wants Brainshelf to be able to match the rest of the app too, and to let each person choose.

## Goals

1. A **"Brainshelf look"** setting with two choices, on the website and on Android:
   - **Arcade:** the current always-dark look, unchanged. **The default.**
   - **Follow app theme:** the same arcade layout, motion and game colours, drawn with the colours of the chosen
     Libravio theme and **bold tiles** (solid game colours), as in the approved mockups
     (`.superpowers/brainstorm/183-1797788053/content/arcade-themed-3.html`, section "Light themes, bold tiles").
2. Android gets the whole arcade spec: the arcade look on every Brainshelf screen, and Books Quiz end to end on the
   client (the server is already live). Both looks are built in from the start.

## Non-goals

- No new Libravio themes, and no change to how the themes themselves look outside Brainshelf.
- No change to the game colours, the game rules, the scoring, the quiz timer or the server.
- The setting is not synced between devices or between the website and the app (the theme is not synced either).
- No iPhone app work: the iPhone keeps using the website.

## Anti-goals (a failure even if it works)

- A themed look that turns pale and loses the game feel. The soft-tint mockup was rejected for this reason; tiles stay
  solid game colours.
- Any text below WCAG AA in any theme and either look.
- Two copies of each screen, one per look, that drift apart. Each screen exists once and only its colours change.

## The setting

- **Label:** "Brainshelf look". **Choices:** "Arcade" (description: "Always dark") and "Follow app theme".
- **Where:** next to the theme choice, in the same place each app already lets you pick the theme (website: where the
  theme picker is; Android: the Appearance part of Settings).
- **Stored:** per device, the way the theme is stored. Website: `localStorage` key `mybooks.brainshelfLook`, values
  `arcade` and `theme`. Android: the same preferences store as the look (`Appearance`), key `brainshelf_look`.
  A missing or unknown value means Arcade.
- **Takes effect** at once, without a reload.

## The "Follow app theme" look

Same structure as Arcade: tile board, game frame (Back, lives, points pot, badge), 3D buttons, stars, finish screen,
confetti, pop and shake, quiz ring and steps. Colours come from two places:

From the Libravio theme:
- **Page:** the theme's page colour, with a faint radial tint of the theme accent at the top.
- **Cards and panels** (HUD pills, question panel, answers, shelf cards, word cards, board rows, About panels): the
  theme's surface colours with the theme's rule colour as border.
- **Text:** the theme's ink and soft ink.
- **Accent:** the theme accent and its on-accent text for the Continue button, the next-tile outline, the active tab
  and the focus glow of inputs.
- **Gold:** the theme's gold for points, stars, the points bar and the power-up (Hint, 50:50).

Kept from the arcade, whatever the theme:
- **Game colours** (Secret Rule `#1fb59a`, Glyph `#9b5de5`, Bridge `#ff9f1c`, First Line `#4f8cff`, Shelf Order
  `#43aa8b`, Books Quiz `#f15bb5`): tiles are **solid** game-colour gradients with dark text `#1a1033`, a light icon
  square, and a 3D shadow in a darker shade of the game colour. Game badges, answer-letter badges, the quiz step in
  progress and Shelf spines use the game colour too.
- **Right and wrong:** green `#1fb59a` and red `#e5484d`, as in the arcade.

Rules:
- **Contrast:** every text meets WCAG AA in all eight website themes and all nine Android looks, including Android's
  "My wallpaper's colours". Where a theme colour would fail behind some text (for example white text on a light
  gold), the text colour is chosen by contrast instead.
- **Motion:** identical in both looks; reduce motion still turns all of it off.
- **Libravio's own frame** (header, bottom bar) is untouched in both looks.

## Approaches considered

1. **Colour slots (chosen).** Every Brainshelf screen reads its colours from one named set of slots (page, surface,
   line, ink, soft ink, accent, on-accent, gold, on-gold, tile ink). Arcade fills the slots with its fixed dark
   palette; Follow fills them from the theme. Screens exist once, so the two looks cannot drift apart.
   - Website: the slots are CSS custom properties on the Brainshelf root. `.bs-arcade` sets the dark values (as today);
     a new `.bs-themed` class maps them to Libravio's theme properties and switches tiles to bold. The few colours
     still hard-coded in `arcade.css` (white overlays, the purple background, white tile text) become slots.
   - Android: one Brainshelf palette object, provided to all Brainshelf composables, with two builders: a fixed
     Arcade palette and one built from the current Material colour scheme of the Libravio look.
2. **A second stylesheet or second set of composables per look.** Rejected: doubles the work and the two looks drift.
3. **Android with Arcade only, setting later.** Rejected: the owner wants the choice on both apps.

## Delivery

Two pull requests, in this order:

1. **Website:** the setting and the "Follow app theme" look. Small; lets the owner try it on the live site first.
2. **Android:** the arcade spec ported to the app (Today board, game frame, five games restyled, finish screen,
   Practice, Board, About, share text with six squares), Books Quiz (model, `quiz_next` and `quiz_answer`, screen,
   timer resuming from the server's `secondsLeft`, 50:50, combo, TalkBack at 10 s and 5 s, answer list when
   finished), and both looks with the setting. Mirrors the website's behaviour, including the review fixes of PR #134
   (Next after time's up moves on; confetti only when the game ends in this visit; "Continue · N of 5 done";
   "I know the rule →").

## Testing

- **Website:** the setting defaults to Arcade, persists, and switches the class on the Brainshelf root at once.
  Screenshots of Today, a game, the quiz and the finish screen in all eight themes in the "Follow" look, plus Arcade
  once, at 390 px and 360 px; no horizontal scroll; contrast checked. Web gate green.
- **Android:** ViewModel tests for the quiz (timer from `secondsLeft`, time's up, 50:50, combo, finish list) and for
  the setting; Compose tests for the frame, tiles, finish screen and quiz; the existing screenshot test extended to
  both looks across the looks. Install on the A51 only with the owner's OK and a database backup first.

## Left to the builder

- Exact slot names, and the exact shades for 3D shadows and the accent tint.
- How "chosen by contrast" is computed (a fixed choice per theme is fine if it is checked).
- Where exactly the setting sits within each app's theme area, as long as it is next to the theme choice.
