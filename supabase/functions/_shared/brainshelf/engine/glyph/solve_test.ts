import { assert, assertEquals, assertFalse } from "jsr:@std/assert@1";
import type { GlyphPublic } from "./judge.ts";
import { decodable, solveGlyph } from "./solve.ts";

// Hand-built language: order SOV, adjective after its noun. Glyph = word index + 1.
const G: Record<string, number> = {
  dog: 1,
  cat: 2,
  fish: 3,
  bird: 4,
  sees: 5,
  eats: 6,
  big: 7,
  red: 8,
};
const ex = (english: string[], glyphWords: string[]) => ({
  english,
  glyphs: glyphWords.map((w) => G[w]),
});

const examples = [
  ex(["dog", "sees", "cat"], ["dog", "cat", "sees"]),
  ex(["cat", "eats", "fish"], ["cat", "fish", "eats"]),
  ex(["big", "fish", "sees", "bird"], ["fish", "big", "bird", "sees"]),
  ex(["bird", "eats", "red", "dog"], ["bird", "dog", "red", "eats"]),
];

Deno.test("solver translates a target with a shape seen in an example", () => {
  const pub: Omit<GlyphPublic, "tiles"> = {
    examples,
    target: [G.cat, G.big, G.dog, G.eats], // big cat eats dog
  };
  assertEquals(solveGlyph(pub), ["big", "cat", "eats", "dog"]);
  assert(decodable(pub));
});

Deno.test("not decodable when a target glyph never appears in examples", () => {
  const pub: Omit<GlyphPublic, "tiles"> = {
    examples,
    target: [G.dog, 99, G.sees], // 99 is unseen
  };
  assertFalse(decodable(pub));
  assertEquals(solveGlyph(pub), null);
});

Deno.test("not decodable when no example has the target's shape", () => {
  // Every glyph resolves, but no example shows where both adjectives go.
  const pub: Omit<GlyphPublic, "tiles"> = {
    examples,
    target: [G.cat, G.big, G.dog, G.red, G.eats], // big cat eats red dog
  };
  assertFalse(decodable(pub));
});

Deno.test("not decodable when a target glyph stays ambiguous", () => {
  // dog and cat always appear together, so their glyphs cannot be told apart.
  const pub: Omit<GlyphPublic, "tiles"> = {
    examples: [
      ex(["dog", "sees", "cat"], ["dog", "cat", "sees"]),
      ex(["cat", "eats", "dog"], ["cat", "dog", "eats"]),
      ex(["fish", "sees", "bird"], ["fish", "bird", "sees"]),
    ],
    target: [G.dog, G.fish, G.eats],
  };
  assertFalse(decodable(pub));
});
