import type { Status } from "./types.ts";

/** Secret Rule: solved 100 minus 5 per test beyond 3 (floor 40), x0.7 with hint; failed 20; else 0. */
export function scoreSecretRule(
  r: { status: Status; tests: number; hintUsed: boolean },
): number {
  if (r.status === "failed") return 20;
  if (r.status !== "solved") return 0;
  const base = Math.max(40, 100 - 5 * Math.max(0, r.tests - 3));
  return Math.round(r.hintUsed ? base * 0.7 : base);
}

/** Glyph: solved 100 minus 20 per wrong try (floor 20), x0.7 with hint; failed or gave up 0. */
export function scoreGlyph(
  r: { status: Status; wrongTries: number; hintUsed: boolean },
): number {
  if (r.status !== "solved") return 0;
  const base = Math.max(20, 100 - 20 * r.wrongTries);
  return Math.round(r.hintUsed ? base * 0.7 : base);
}

/** Bridge: solved 100 (at or under the common-word shortest), 80 for one more link, 60 for two more; x0.7 with hint; gave up 0. */
export function scoreBridge(
  r: { status: Status; links: number; shortest: number; hintUsed: boolean },
): number {
  // A solved chain has at least one link; anything else is a bug upstream, never a free 100.
  if (r.status !== "solved" || !(r.links >= 1)) return 0;
  const extra = Math.max(0, r.links - r.shortest);
  const base = Math.max(60, 100 - 20 * extra);
  return Math.round(r.hintUsed ? base * 0.7 : base);
}

/** First Line: solved 100 minus 15 per wrong guess (floor 25), x0.7 with hint; failed or gave up 0. */
export function scoreFirstLine(
  r: { status: Status; wrongGuesses: number; hintUsed: boolean },
): number {
  // A negative or non-numeric count is a bug upstream, never a free score.
  if (r.status !== "solved" || !(r.wrongGuesses >= 0)) return 0;
  const base = Math.max(25, 100 - 15 * r.wrongGuesses);
  return Math.round(r.hintUsed ? base * 0.7 : base);
}

/** Shelf Order: solved on try 1/2/3/4 scores 100/80/60/40, x0.7 with hint; failed or gave up 0. */
export function scoreShelfOrder(
  r: { status: Status; tries: number; hintUsed: boolean },
): number {
  // `tries` counts the solving try; outside 1-4 is a bug upstream, never a free score.
  if (r.status !== "solved" || !(r.tries >= 1 && r.tries <= 4)) return 0;
  const base = 120 - 20 * r.tries;
  return Math.round(r.hintUsed ? base * 0.7 : base);
}

/** Books Quiz: 20 per right answer, 10 if the 50:50 hint was used on it; at most 100. */
export function scoreBooksQuiz(
  r: { correct: number; correctWithHint: number },
): number {
  const hinted = Math.max(0, Math.min(r.correctWithHint, r.correct));
  return Math.min(100, 20 * (r.correct - hinted) + 10 * hinted);
}
