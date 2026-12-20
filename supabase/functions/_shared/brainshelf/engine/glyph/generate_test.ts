import { assert, assertEquals, assertFalse } from "jsr:@std/assert@1";
import { difficultyFor } from "../day.ts";
import { connected, edgeCount } from "./glyphs.ts";
import { generateGlyph } from "./generate.ts";
import { TEST_SEED_KEY as K } from "../testing.ts";
import { decodable, solveGlyph } from "./solve.ts";
import { ADJECTIVES, NOT } from "./words.ts";

/** `count` dates from `start`, `step` days apart. */
function days(start: string, count: number, step = 1): string[] {
  const t0 = Date.parse(`${start}T00:00:00Z`);
  return Array.from(
    { length: count },
    (_, i) => new Date(t0 + i * step * 86_400_000).toISOString().slice(0, 10),
  );
}

Deno.test("200 consecutive days generate and are decodable", () => {
  for (const d of days("2027-01-04", 200)) {
    const p = generateGlyph(d, K);
    assert(decodable(p.public), d);
  }
});

Deno.test("200 days: the solver's translation is the answer and the puzzle is well-formed", () => {
  for (const d of days("2027-01-04", 200)) {
    const p = generateGlyph(d, K);
    const { examples, target, tiles } = p.public;
    assertEquals(p.kind, "glyph");
    assertEquals(p.date, d);
    assertEquals(p.difficulty, difficultyFor(d));
    assertEquals(solveGlyph(p.public), p.secret.answer, d);
    assertEquals(examples.length, 4, d);

    // Every word has one glyph; glyphs are distinct, connected, 3–6 edges.
    const glyphs = Object.values(p.secret.dictionary);
    assertEquals(new Set(glyphs).size, glyphs.length, d);
    for (const g of glyphs) {
      assert(edgeCount(g) >= 3 && edgeCount(g) <= 6 && connected(g), d);
    }
    for (const e of examples) {
      assertEquals(
        [...e.glyphs].sort(),
        e.english.map((w) => p.secret.dictionary[w]).sort(),
        d,
      );
    }
    assertEquals(
      [...target].sort(),
      p.secret.answer.map((w) => p.secret.dictionary[w]).sort(),
      d,
    );

    // Target and examples are distinct sentences.
    const sentences = [...examples.map((e) => e.english), p.secret.answer]
      .map((x) => x.join(" "));
    assertEquals(new Set(sentences).size, 5, d);

    // Tiles: the answer plus up to 3 decoys from the examples, no repeats.
    assertEquals(new Set(tiles).size, tiles.length, d);
    const decoys = tiles.filter((t) => !p.secret.answer.includes(t));
    assertEquals(tiles.length - decoys.length, p.secret.answer.length, d);
    assert(decoys.length <= 3, d);
    const exampleWords = new Set(examples.flatMap((e) => e.english));
    for (const t of decoys) assert(exampleWords.has(t), d);
  }
});

Deno.test("difficulty sets order, adjectives and negation", () => {
  for (const d of days("2027-01-04", 140)) {
    const p = generateGlyph(d, K);
    const words = [
      ...p.public.examples.flatMap((e) => e.english),
      ...p.secret.answer,
    ];
    const hasAdj = words.some((w) => ADJECTIVES.includes(w));
    const hasNot = words.includes(NOT);
    if (p.difficulty <= 2) {
      assertEquals(p.secret.order, "SVO", d);
      assertFalse(hasAdj, d);
      assertFalse(hasNot, d);
    } else {
      assert(p.secret.answer.some((w) => ADJECTIVES.includes(w)), d);
    }
    if (p.difficulty <= 4) assertFalse(hasNot, d);
  }
  const orders = new Set(
    days("2027-01-06", 60, 7).map((d) => generateGlyph(d, K).secret.order),
  );
  assertEquals(orders.size, 6);
});

Deno.test("generation is deterministic", () => {
  assertEquals(generateGlyph("2027-03-07", K), generateGlyph("2027-03-07", K));
});

Deno.test("Monday is plain SVO with three words", () => {
  const p = generateGlyph("2026-12-14", K);
  assertEquals(p.difficulty, 1);
  assertEquals(p.secret.order, "SVO");
  assertEquals(p.secret.answer.length, 3);
});

Deno.test("Sunday can use negation", () => {
  assert(
    days("2027-01-10", 30, 7).some((d) =>
      generateGlyph(d, K).secret.answer.includes("not")
    ),
  );
});

Deno.test("tiles contain the answer and no secret fields leak", () => {
  for (const d of days("2027-01-04", 14)) {
    const p = generateGlyph(d, K);
    for (const w of p.secret.answer) assert(p.public.tiles.includes(w));
    assertEquals(Object.keys(p.public).sort(), ["examples", "target", "tiles"]);
    assertFalse("dictionary" in p.public);
    assertFalse("answer" in p.public);
    assertFalse("order" in p.public);
  }
});
