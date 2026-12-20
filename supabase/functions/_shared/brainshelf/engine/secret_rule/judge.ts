import { type Domain, normalizeItem, RULES } from "./rules.ts";

export interface SecretRulePublic {
  domain: Domain;
  examples: { item: string; fits: boolean }[];
  checkItems: string[];
}
export interface SecretRuleSecret {
  ruleId: string;
  answers: boolean[];
}

export const MAX_TESTS = 50;

export function testItem(
  p: SecretRulePublic,
  s: SecretRuleSecret,
  raw: string,
): { ok: true; item: string; fits: boolean } | {
  ok: false;
  reason: "invalid_item";
} {
  const item = normalizeItem(p.domain, raw);
  const rule = RULES.find((r) => r.id === s.ruleId);
  if (item === null || !rule) return { ok: false, reason: "invalid_item" };
  return { ok: true, item, fits: rule.fits(item) };
}

/** True when the player's five answers all match the secret ones. */
export function classify(s: SecretRuleSecret, answers: boolean[]): boolean {
  return answers.length === s.answers.length &&
    s.answers.every((a, i) => a === answers[i]);
}
