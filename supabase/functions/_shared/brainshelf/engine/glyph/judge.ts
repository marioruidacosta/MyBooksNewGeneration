import type { Glyph } from "./glyphs.ts";

export interface GlyphPublic {
  examples: { glyphs: Glyph[]; english: string[] }[];
  target: Glyph[];
  tiles: string[];
}
export interface GlyphSecret {
  answer: string[];
  dictionary: Record<string, Glyph>;
  order: string;
  adjectiveAfterNoun: boolean;
  negationAfterVerb: boolean;
}

export const MAX_GLYPH_TRIES = 5;

/** Trims and lowercases the tokens, then wants the exact answer sequence. */
export function judgeGlyph(s: GlyphSecret, tokens: string[]): boolean {
  const t = tokens.map((x) => x.trim().toLowerCase());
  return t.length === s.answer.length && s.answer.every((w, i) => w === t[i]);
}

/** Meaning of the unrevealed target glyph seen in the fewest examples. */
export function glyphHint(
  pub: GlyphPublic,
  s: GlyphSecret,
  alreadyRevealed: Glyph[],
): { glyph: Glyph; meaning: string } {
  const seenIn = (g: Glyph) =>
    pub.examples.filter((e) => e.glyphs.includes(g)).length;
  let best: Glyph | null = null;
  for (const g of pub.target) {
    if (alreadyRevealed.includes(g)) continue;
    if (best === null || seenIn(g) < seenIn(best)) best = g;
  }
  if (best === null) {
    throw new Error("glyph hint: every target glyph is already revealed");
  }
  const meaning = Object.keys(s.dictionary).find((w) =>
    s.dictionary[w] === best
  );
  if (meaning === undefined) {
    throw new Error(`glyph hint: glyph ${best} is not in the dictionary`);
  }
  return { glyph: best, meaning };
}
