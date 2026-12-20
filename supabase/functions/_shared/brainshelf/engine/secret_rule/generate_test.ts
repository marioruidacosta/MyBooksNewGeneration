import { assert, assertEquals, assertFalse } from "jsr:@std/assert@1";
import { difficultyFor } from "../day.ts";
import { generateSecretRule, tierFor } from "./generate.ts";
import { TEST_SEED_KEY as K } from "../testing.ts";
import { RULES } from "./rules.ts";

const WORDS = [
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
  "tent",
  "queue",
  "stone",
  "hello",
  "ant",
  "sun",
  "chair",
  "house",
  "river",
  "cloud",
  "bread",
  "water",
  "light",
  "music",
  "paper",
  "green",
  "horse",
  "tiger",
  "pencil",
  "garden",
  "window",
  "bridge",
  "candle",
  "mirror",
  "orange",
  "yellow",
  "summer",
  "winter",
  "friend",
  "market",
  "island",
  "forest",
  "silver",
  "basket",
  "rabbit",
  "pillow",
  "engine",
  "anchor",
  "ocean",
  "radar",
  "civic",
  "eerie",
  "adder",
  "ghost",
];

function rule(id: string) {
  return RULES.find((r) => r.id === id)!;
}

function tierOf(id: string) {
  return RULES.find((r) => r.id === id)!.tier;
}

Deno.test("generation is deterministic and well-formed", () => {
  const a = generateSecretRule("2026-12-14", WORDS, K);
  const b = generateSecretRule("2026-12-14", WORDS, K);
  assertEquals(a, b);
  assertEquals(a.kind, "secret_rule");
  assertEquals(a.public.examples.length, 3);
  assertEquals(a.public.checkItems.length, 5);
  assertEquals(
    new Set([...a.public.examples.map((e) => e.item), ...a.public.checkItems])
      .size,
    8,
  );
  const fits = a.secret.answers.filter(Boolean).length;
  assert(fits >= 2 && fits <= 3);
  assertEquals(tierOf(a.secret.ruleId), 1); // Monday
});

Deno.test("every day for a year: tier, examples and answers are consistent", () => {
  for (let i = 0; i < 365; i++) {
    const date = new Date(Date.UTC(2026, 11, 14 + i)).toISOString().slice(
      0,
      10,
    );
    const g = generateSecretRule(date, WORDS, K);
    const r = rule(g.secret.ruleId);
    assertEquals(g.difficulty, difficultyFor(date));
    assertEquals(r.tier, tierFor(g.difficulty), date);
    assertEquals(r.domain, g.public.domain);
    const ex = g.public.examples;
    assertEquals(ex.filter((e) => e.fits).length, 2, date);
    for (const e of ex) assertEquals(r.fits(e.item), e.fits, date);
    assertEquals(
      g.public.checkItems.map((x) => r.fits(x)),
      g.secret.answers,
      date,
    );
    const nf = g.secret.answers.filter((x) => !x).length;
    assert(nf >= 2 && nf <= 3, date);
    assertEquals(
      new Set([...ex.map((e) => e.item), ...g.public.checkItems]).size,
      8,
      date,
    );
  }
});

Deno.test("public part never names the rule", () => {
  for (let i = 0; i < 30; i++) {
    const date = new Date(Date.UTC(2026, 11, 14 + i)).toISOString().slice(
      0,
      10,
    );
    const g = generateSecretRule(date, WORDS, K);
    assertFalse(JSON.stringify(g.public).includes(g.secret.ruleId));
    assertFalse("answers" in g.public);
  }
});

Deno.test("tiny vocabulary falls back to number rules, never loops", () => {
  for (let i = 0; i < 14; i++) {
    const date = new Date(Date.UTC(2026, 11, 14 + i)).toISOString().slice(
      0,
      10,
    );
    const g = generateSecretRule(date, ["cat", "dog"], K);
    assertEquals(g.public.domain, "number");
  }
});

Deno.test("a year with the real common words uses both word and number rules", async () => {
  const common = (await Deno.readTextFile("data/common-words.txt")).split("\n").filter(Boolean);
  const domains = new Set<string>();
  for (let i = 0; i < 365; i++) {
    const date = new Date(Date.UTC(2026, 11, 14 + i)).toISOString().slice(0, 10);
    domains.add(generateSecretRule(date, common, K).public.domain);
  }
  assertEquals([...domains].sort(), ["number", "word"]);
});
