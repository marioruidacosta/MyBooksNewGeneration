import { assert, assertEquals } from "jsr:@std/assert@1";
import { classify, MAX_TESTS, testItem } from "./judge.ts";
import type { SecretRulePublic, SecretRuleSecret } from "./judge.ts";

const wordPub: SecretRulePublic = {
  domain: "word",
  examples: [],
  checkItems: [],
};
const wordSec: SecretRuleSecret = {
  ruleId: "double_letter",
  answers: [true, false, true, false, true],
};
const numPub: SecretRulePublic = {
  domain: "number",
  examples: [],
  checkItems: [],
};
const numSec: SecretRuleSecret = {
  ruleId: "prime",
  answers: [true, false, true, false, true],
};

Deno.test("invalid test item is rejected", () => {
  assertEquals(testItem(wordPub, wordSec, "c@t"), {
    ok: false,
    reason: "invalid_item",
  });
  assertEquals(testItem(wordPub, wordSec, ""), {
    ok: false,
    reason: "invalid_item",
  });
  assertEquals(testItem(wordPub, wordSec, "café"), {
    ok: false,
    reason: "invalid_item",
  });
  assertEquals(testItem(numPub, numSec, "-3"), {
    ok: false,
    reason: "invalid_item",
  });
  assertEquals(testItem(numPub, numSec, "abc"), {
    ok: false,
    reason: "invalid_item",
  });
});

Deno.test("valid items are normalised and judged", () => {
  assertEquals(testItem(wordPub, wordSec, " BOOK "), {
    ok: true,
    item: "book",
    fits: true,
  });
  assertEquals(testItem(wordPub, wordSec, "cat"), {
    ok: true,
    item: "cat",
    fits: false,
  });
  assertEquals(testItem(numPub, numSec, "097"), {
    ok: true,
    item: "97",
    fits: true,
  });
  assertEquals(testItem(numPub, numSec, "91"), {
    ok: true,
    item: "91",
    fits: false,
  });
});

Deno.test("classify needs all five to match", () => {
  assert(classify(wordSec, [true, false, true, false, true]));
  assert(!classify(wordSec, [true, false, true, false, false]));
  assert(!classify(wordSec, [true, false, true]));
  assert(!classify(wordSec, [true, false, true, false, true, true]));
});

Deno.test("MAX_TESTS", () => assertEquals(MAX_TESTS, 50));
