import { mulberry32, pick, seedFor, shuffle } from "../rng.ts";
import { difficultyFor } from "../day.ts";
import type { Difficulty, GeneratedPuzzle } from "../types.ts";
import type { SecretRulePublic, SecretRuleSecret } from "./judge.ts";
import { normalizeItem, type Rule, RULES } from "./rules.ts";

export function tierFor(d: Difficulty): 1 | 2 | 3 {
  return d <= 2 ? 1 : d <= 5 ? 2 : 3;
}

function poolFor(rule: Rule, words: readonly string[]): string[] {
  if (rule.domain === "number") {
    return Array.from({ length: 990 }, (_, i) => String(i + 10));
  }
  const seen = new Set<string>();
  for (const w of words) {
    const n = normalizeItem("word", w);
    if (n !== null && n.length >= 3 && n.length <= 9) seen.add(n);
  }
  return [...seen];
}

export function generateSecretRule(
  date: string,
  words: readonly string[],
  key: string,
): GeneratedPuzzle<SecretRulePublic, SecretRuleSecret> {
  const difficulty = difficultyFor(date);
  const rng = mulberry32(seedFor(key, date, "secret_rule"));
  const candidates = shuffle(
    rng,
    RULES.filter((r) => r.tier === tierFor(difficulty)),
  );
  const checkFits = pick(rng, [2, 3]); // of the 5 check items; examples are always 2 fit + 1 not

  // Bounded: at most one pass over the tier's rules.
  for (const rule of candidates) {
    const pool = shuffle(rng, poolFor(rule, words));
    const fit = pool.filter((x) => rule.fits(x));
    const notFit = pool.filter((x) => !rule.fits(x));
    if (fit.length < 2 + checkFits || notFit.length < 1 + (5 - checkFits)) {
      continue;
    }

    const examples = shuffle(rng, [
      { item: fit[0], fits: true },
      { item: fit[1], fits: true },
      { item: notFit[0], fits: false },
    ]);
    const checkItems = shuffle(rng, [
      ...fit.slice(2, 2 + checkFits),
      ...notFit.slice(1, 1 + 5 - checkFits),
    ]);
    return {
      kind: "secret_rule",
      date,
      difficulty,
      public: { domain: rule.domain, examples, checkItems },
      secret: { ruleId: rule.id, answers: checkItems.map((x) => rule.fits(x)) },
    };
  }
  throw new Error(
    `secret_rule: no rule of tier ${
      tierFor(difficulty)
    } has enough items for ${date} (word list too small?)`,
  );
}
