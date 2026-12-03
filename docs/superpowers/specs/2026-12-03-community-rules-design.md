# Community rules

**Why:** Google Play's user-generated content policy expects users to accept content rules before they post. MyBooks'
community has profiles, photos, reviews and notes; without rules, the first production review is likely to reject the
app (found by the Play release review, 3 Dec 2026). Small change, approved by the user.

**What:**
- **The page.** `docs/community-rules.html` (published by GitHub Pages at
  `https://marioruidacosta.github.io/MyBooksNewGeneration/community-rules.html`), English then Portuguese.
  - Not allowed: harassment or bullying, hate, sexual content, violence or threats, spam, pretending to be someone
    else, sharing other people's personal details, anything illegal.
  - What happens: reports are read, content that breaks the rules is removed, and accounts that break them can be
    blocked or deleted.
  - How to report, and the contact address.
  - Linked from `docs/index.html` and from the privacy page's community section.
- **One line where a profile is created**, just above the Create profile button (after the final review: so whenever the
  button is on screen, so is the line; and screen readers read it first): "By creating a profile you agree to the
  community rules.", where "community rules" links to the page.
  - Android: the username step of `SignInScreen`.
  - Website: `JoinCommunity`.
- **The guide.** `docs/play-release.md` step 8 names the page for Play's user-generated content questions.

**Approaches:** a line ("by creating a profile you agree") or a tick box that must be checked. The line was chosen:
Play accepts it, and a box is one more tap for nothing.

**Non-goals:** moderation tools, and changing what reporting or blocking do.

**My calls:**
- The Android line is a small composable of its own (`CommunityRulesNote`), so a test can check it without a sign-in
  flow.
- The website links with `${BASE_URL}../community-rules.html`, as its privacy link does.
