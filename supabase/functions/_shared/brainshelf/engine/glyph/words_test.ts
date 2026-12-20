import { assert, assertEquals } from "jsr:@std/assert@1";
import { ADJECTIVES, NOT, NOUNS, VERBS } from "./words.ts";

Deno.test("word lists have the planned sizes and no overlap", () => {
  assertEquals(NOUNS.length, 16);
  assertEquals(VERBS.length, 12);
  assertEquals(ADJECTIVES.length, 10);
  const all = [...NOUNS, ...VERBS, ...ADJECTIVES, NOT];
  assertEquals(new Set(all).size, all.length);
  for (const w of all) assert(/^[a-z]+$/.test(w), w);
  for (const v of VERBS) assert(v.endsWith("s"), v); // third-person form
});
