import type { Glyph } from "./glyphs.ts";
import type { GlyphPublic } from "./judge.ts";
import { ADJECTIVES, NOT, NOUNS, VERBS } from "./words.ts";

type Role = "adjS" | "S" | "not" | "V" | "adjO" | "O";
const ENGLISH_ORDER: readonly Role[] = ["adjS", "S", "not", "V", "adjO", "O"];

/** Word class, which any English reader knows. */
function wordClass(w: string): "N" | "V" | "A" | "not" | null {
  if (NOUNS.includes(w)) return "N";
  if (VERBS.includes(w)) return "V";
  if (ADJECTIVES.includes(w)) return "A";
  return w === NOT ? "not" : null;
}

function roleClass(r: Role): string {
  return r === "S" || r === "O" ? "N" : r === "adjS" || r === "adjO" ? "A" : r;
}

/** Role of each word in an English sentence `[adjS] S [not] V [adjO] O`. */
function englishRoles(english: string[]): Map<string, Role> {
  const roles = new Map<string, Role>();
  let afterVerb = false;
  for (const w of english) {
    const c = wordClass(w);
    if (c === "V") {
      roles.set(w, "V");
      afterVerb = true;
    } else if (c === "not") roles.set(w, "not");
    else if (c === "A") roles.set(w, afterVerb ? "adjO" : "adjS");
    else if (c === "N") roles.set(w, afterVerb ? "O" : "S");
  }
  return roles;
}

/**
 * The meanings a player can pin down from the examples alone. A glyph's
 * candidates are the words shared by every example that has it, minus the
 * words of every example without it; then a glyph with one candidate claims
 * that word from the others, until nothing changes.
 */
export function resolveGlyphs(
  examples: GlyphPublic["examples"],
): Map<Glyph, string> {
  const candidates = new Map<Glyph, Set<string>>();
  for (const g of new Set(examples.flatMap((e) => e.glyphs))) {
    const withG = examples.filter((e) => e.glyphs.includes(g));
    const set = new Set(
      withG[0].english.filter((w) => withG.every((e) => e.english.includes(w))),
    );
    for (const e of examples) {
      if (!e.glyphs.includes(g)) { for (const w of e.english) set.delete(w); }
    }
    candidates.set(g, set);
  }
  let changed = true;
  while (changed) {
    changed = false;
    for (const [g, set] of candidates) {
      if (set.size !== 1) continue;
      const [w] = set;
      for (const [h, other] of candidates) {
        if (h !== g && other.delete(w)) changed = true;
      }
    }
  }
  const meanings = new Map<Glyph, string>();
  for (const [g, set] of candidates) {
    if (set.size === 1) meanings.set(g, [...set][0]);
  }
  return meanings;
}

/**
 * Translates the target as a player would: every target glyph must resolve,
 * and an example whose glyphs all resolve must show the same pattern of word
 * classes (so the same shape: which of adjS, adjO, not are present); its word
 * order is then copied. Null when the examples are not enough.
 */
export function solveGlyph(pub: Omit<GlyphPublic, "tiles">): string[] | null {
  const meanings = resolveGlyphs(pub.examples);
  const words = pub.target.map((g) => meanings.get(g));
  if (words.some((w) => w === undefined)) return null;
  const pattern = words.map((w) => wordClass(w!)).join(" ");
  for (const e of pub.examples) {
    const roleOf = englishRoles(e.english);
    const roles = e.glyphs.map((g) => {
      const w = meanings.get(g);
      return w === undefined ? undefined : roleOf.get(w);
    });
    if (roles.some((r) => r === undefined)) continue;
    if (roles.map((r) => roleClass(r!)).join(" ") !== pattern) continue;
    const byRole = new Map(roles.map((r, i) => [r!, words[i]!]));
    return ENGLISH_ORDER.filter((r) => byRole.has(r)).map((r) =>
      byRole.get(r)!
    );
  }
  return null;
}

/** True when a player can translate the target from the examples alone. */
export function decodable(pub: Omit<GlyphPublic, "tiles">): boolean {
  return solveGlyph(pub) !== null;
}
