# Community Rules Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A community-rules page, linked where profiles are created on Android and the website.

**Architecture:** a static page in `docs/`; one line with a link under Create profile, in `SignInScreen` (Android) and
`JoinCommunity` (web).

**Tech Stack:** HTML; Compose (Robolectric test); React (Vitest + Testing Library).

**Spec:** `docs/superpowers/specs/2026-12-03-community-rules-design.md`

## Global Constraints

- Branch `feature/community-rules`. Commits end with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- **Copy, verbatim:** "By creating a profile you agree to the community rules." The link text is "community rules".
- **URL:** `https://marioruidacosta.github.io/MyBooksNewGeneration/community-rules.html`. On the web, the link is
  `${import.meta.env.BASE_URL}../community-rules.html`.
- `python scripts/check-public-pages.py` stays OK.

## Review Focus

1. **The link opening nothing on Android** (no browser, or a bad URI): it opens through `LocalUriHandler`, the way the
   rest of the app opens links. Pinned by `communityRulesNoteOpensTheRules`.
2. **The website link going to the app's own route** instead of the docs page: pinned by `joinLinksTheCommunityRules`
   (the href ends with `/community-rules.html` and isn't a router path).

---

### Task 1: The rules page

**Files:** create `docs/community-rules.html`; modify `docs/index.html` and `docs/privacy.html` (one link each).

- [ ] Write the page, in the same style as `test.html`: English, then Portuguese; the contact is the app address.
- [ ] Check: `python scripts/check-public-pages.py` gives PUBLIC PAGES OK, and Chromium at 390 px shows no sideways
  scroll.
- [ ] Commit: "Community rules page".

### Task 2: Website line

**Files:** modify `web/src/community/JoinCommunity.tsx` and `web/src/community/community.test.tsx`.

- [ ] Test `joinLinksTheCommunityRules`: the Join page shows the sentence, and its link "community rules" has an
  `href` that ends with `community-rules.html`. Watch it fail.
- [ ] Add `<p className="hint">` with the sentence under the Create profile button. Test passes; the quick gate is OK.
- [ ] Commit: "Website: profiles are created under the community rules".

### Task 3: Android line

**Files:** create `shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/social/CommunityRulesNote.kt`
(`@Composable fun CommunityRulesNote(modifier: Modifier = Modifier)`, plus `const val COMMUNITY_RULES_URL`); modify
`SignInScreen.kt` (under Create profile); test in `androidApp/src/test/kotlin/com/mcosta/mybooks/CommunityRulesNoteTest.kt`.

- [ ] Test `communityRulesNoteOpensTheRules` (Robolectric):
  - the sentence shows;
  - clicking "community rules" calls a fake `UriHandler` provided through `LocalUriHandler` with the URL.

  Watch it fail.
- [ ] Implement with `buildAnnotatedString` and `LinkAnnotation.Url` (the link opens through `LocalUriHandler`).
  Test passes; the Android gate is OK.
- [ ] Commit: "Android: profiles are created under the community rules".
- [ ] Guide: `docs/play-release.md` step 8 gets a line: "User-generated content: the community rules at
  …/community-rules.html; people agree to them when they create a profile; reports are read and acted on."
