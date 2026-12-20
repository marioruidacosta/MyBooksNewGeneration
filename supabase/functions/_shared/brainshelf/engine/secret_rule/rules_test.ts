import { assert, assertEquals, assertFalse } from "jsr:@std/assert@1";
import { normalizeItem, RULES } from "./rules.ts";

export function rule(id: string) {
  const r = RULES.find((x) => x.id === id);
  if (!r) throw new Error(`no rule ${id}`);
  return r;
}

const WORD_POOL = [
  "apple",
  "book",
  "table",
  "almost",
  "eye",
  "level",
  "cat",
  "umbrella",
  "sky",
  "dog",
  "ice",
  "banana",
  "tree",
  "moon",
  "abbey",
  "bee",
  "ox",
  "tent",
  "a",
  "queue",
  "rhythm",
  "stone",
  "aegis",
  "hello",
  "dim",
  "ant",
  "sun",
];
const NUMBER_POOL = Array.from({ length: 999 }, (_, i) => String(i + 1));

Deno.test("rule library has the fixed ids and tiers", () => {
  const tiers = (t: number, d: string) =>
    RULES.filter((r) => r.tier === t && r.domain === d).map((r) => r.id).sort();
  assertEquals(tiers(1, "word"), [
    "double_letter",
    "even_length",
    "same_first_last",
    "starts_with_vowel",
  ]);
  assertEquals(tiers(1, "number"), ["contains_7", "digit_sum_even"]);
  assertEquals(tiers(2, "word"), [
    "exactly_two_vowels",
    "first_before_last",
    "no_letter_e",
  ]);
  assertEquals(tiers(2, "number"), ["divisible_by_3", "palindrome"]);
  assertEquals(tiers(3, "word"), ["letters_in_order"]);
  assertEquals(tiers(3, "number"), ["digits_increasing", "prime"]);
  for (const r of RULES) assert(r.hint.length > 0 && r.explanation.length > 0);
});

Deno.test("every rule has examples on both sides", () => {
  for (const r of RULES) {
    const pool = r.domain === "word" ? WORD_POOL : NUMBER_POOL;
    assert(pool.some((x) => r.fits(x)), `${r.id} has no fitting item`);
    assert(pool.some((x) => !r.fits(x)), `${r.id} has no non-fitting item`);
  }
});

Deno.test("letters_in_order", () => {
  const r = rule("letters_in_order");
  assert(r.fits("almost"));
  assertFalse(r.fits("table"));
});

Deno.test("prime", () => {
  const r = rule("prime");
  assert(r.fits("97"));
  assertFalse(r.fits("91"));
  assertFalse(r.fits("1"));
  assertFalse(r.fits("0"));
  assert(r.fits("2"));
});

Deno.test("word rules", () => {
  assert(rule("double_letter").fits("book"));
  assertFalse(rule("double_letter").fits("cat"));
  assert(rule("same_first_last").fits("level"));
  assert(rule("even_length").fits("tree"));
  assertFalse(rule("even_length").fits("tents"));
  assert(rule("starts_with_vowel").fits("apple"));
  assert(rule("no_letter_e").fits("dog"));
  assertFalse(rule("no_letter_e").fits("tree"));
  assert(rule("exactly_two_vowels").fits("moon"));
  assertFalse(rule("exactly_two_vowels").fits("banana"));
  assert(rule("first_before_last").fits("cat"));
  assertFalse(rule("first_before_last").fits("doga"));
  assertFalse(rule("first_before_last").fits("level"));
});

Deno.test("number rules", () => {
  assert(rule("digit_sum_even").fits("11"));
  assertFalse(rule("digit_sum_even").fits("12"));
  assert(rule("contains_7").fits("172"));
  assert(rule("divisible_by_3").fits("123"));
  assertFalse(rule("divisible_by_3").fits("124"));
  assert(rule("palindrome").fits("121"));
  assertFalse(rule("palindrome").fits("122"));
  assert(rule("digits_increasing").fits("159"));
  assertFalse(rule("digits_increasing").fits("155"));
});

// One digit has nothing to compare, so these rules hold vacuously. Puzzles draw numbers from
// 10 to 999 only, so a single digit never reaches a player.
Deno.test("single digit: palindrome and digits_increasing hold vacuously", () => {
  assert(rule("palindrome").fits("7"));
  assert(rule("digits_increasing").fits("7"));
});

Deno.test("normalize", () => {
  assertEquals(normalizeItem("word", " Apple "), "apple");
  assertEquals(normalizeItem("word", "café"), null);
  assertEquals(normalizeItem("word", ""), null);
  assertEquals(normalizeItem("word", "abcdefghijklmnop"), null);
  assertEquals(normalizeItem("word", "c@t"), null);
  assertEquals(normalizeItem("number", "007"), "7");
  assertEquals(normalizeItem("number", "0"), "0");
  assertEquals(normalizeItem("number", "-3"), null);
  assertEquals(normalizeItem("number", "12345"), null);
  assertEquals(normalizeItem("number", "1.5"), null);
});
