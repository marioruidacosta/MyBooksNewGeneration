import { assert, assertEquals, assertFalse, assertThrows } from "jsr:@std/assert@1";
import {
  glyphHint,
  type GlyphPublic,
  type GlyphSecret,
  judgeGlyph,
  MAX_GLYPH_TRIES,
} from "./judge.ts";

const s: GlyphSecret = {
  answer: ["big", "dog", "sees", "cat"],
  dictionary: { big: 10, dog: 11, sees: 12, cat: 13, fish: 14 },
  order: "SVO",
  adjectiveAfterNoun: false,
  negationAfterVerb: false,
};
const pub: GlyphPublic = {
  examples: [
    { glyphs: [11, 12, 13], english: ["dog", "sees", "cat"] },
    { glyphs: [13, 12, 14], english: ["cat", "sees", "fish"] },
    { glyphs: [10, 14, 12, 11], english: ["big", "fish", "sees", "dog"] },
    { glyphs: [14, 12, 11], english: ["fish", "sees", "dog"] },
  ],
  target: [10, 11, 12, 13],
  tiles: ["big", "dog", "sees", "cat", "fish"],
};

Deno.test("judge ignores case and spaces", () => {
  assert(judgeGlyph(s, [" Big", "DOG", "sees", "cat"]));
});

Deno.test("judge wants the exact sequence", () => {
  assertFalse(judgeGlyph(s, ["dog", "big", "sees", "cat"]));
  assertFalse(judgeGlyph(s, ["big", "dog", "sees"]));
  assertFalse(judgeGlyph(s, ["big", "dog", "sees", "cat", "cat"]));
  assertFalse(judgeGlyph(s, []));
});

Deno.test("five tries per glyph puzzle", () => {
  assertEquals(MAX_GLYPH_TRIES, 5);
});

Deno.test("hint reveals the target glyph seen in the fewest examples", () => {
  // Examples containing: big 1, dog 3, sees 4, cat 2.
  assertEquals(glyphHint(pub, s, []), { glyph: 10, meaning: "big" });
  assertEquals(glyphHint(pub, s, [10]), { glyph: 13, meaning: "cat" });
  assertEquals(glyphHint(pub, s, [10, 13]), { glyph: 11, meaning: "dog" });
});

Deno.test("hint throws when every target glyph is revealed", () => {
  assertThrows(() => glyphHint(pub, s, [10, 11, 12, 13]));
});
