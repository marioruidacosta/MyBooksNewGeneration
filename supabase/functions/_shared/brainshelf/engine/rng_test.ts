import { assertEquals, assertNotEquals, assertThrows } from "jsr:@std/assert@1";
import { MIN_SEED_KEY_LENGTH, mulberry32, pick, seedFor, shuffle } from "./rng.ts";
import { TEST_SEED_KEY } from "./testing.ts";

const K = TEST_SEED_KEY;

Deno.test("same seed, same sequence", () => {
  const a = mulberry32(seedFor(K, "2026-12-14", "glyph"));
  const b = mulberry32(seedFor(K, "2026-12-14", "glyph"));
  assertEquals([a(), a(), a()], [b(), b(), b()]);
});

Deno.test("kind changes the seed", () =>
  assertNotEquals(
    seedFor(K, "2026-12-14", "glyph"),
    seedFor(K, "2026-12-14", "bridge"),
  ));

Deno.test("salt changes the seed", () =>
  assertNotEquals(
    seedFor(K, "2026-12-14", "glyph"),
    seedFor(K, "2026-12-14", "glyph", 1),
  ));

Deno.test("key changes the seed", () =>
  assertNotEquals(
    seedFor(K, "2026-12-14", "glyph"),
    seedFor(K + "x", "2026-12-14", "glyph"),
  ));

// Golden vectors computed independently (Python hmac/hashlib):
// first 4 bytes, big-endian, of HMAC-SHA256(key, "date|kind|salt").
Deno.test("seedFor golden vectors", () => {
  assertEquals(seedFor(K, "2026-12-14", "glyph"), 0x30ad4d24);
  assertEquals(seedFor(K, "2026-12-14", "glyph", 0), 0x30ad4d24);
  assertEquals(seedFor(K, "2026-12-14", "bridge"), 0x788b56c9);
  assertEquals(seedFor(K, "2026-12-14", "glyph", 1), 0x94759846);
});

Deno.test("seedFor refuses a short or missing key", () => {
  assertThrows(() => seedFor("", "2026-12-14", "glyph"), Error, "seed key");
  assertThrows(
    () => seedFor("x".repeat(MIN_SEED_KEY_LENGTH - 1), "2026-12-14", "glyph"),
    Error,
    "seed key",
  );
});

// Golden vectors from an independent Python port of mulberry32.
Deno.test("mulberry32 golden vectors", () => {
  const r = mulberry32(42);
  assertEquals([r(), r(), r()], [0.6011037519201636, 0.44829055899754167, 0.8524657934904099]);
  const z = mulberry32(0);
  assertEquals([z(), z(), z()], [0.26642920868471265, 0.0003297457005828619, 0.2232720274478197]);
});

Deno.test("rng floats stay in [0,1)", () => {
  const r = mulberry32(42);
  for (let i = 0; i < 1000; i++) {
    const v = r();
    if (v < 0 || v >= 1) throw new Error(`out of range: ${v}`);
  }
});

Deno.test("pick returns an item, deterministically", () => {
  const items = ["a", "b", "c"] as const;
  assertEquals(pick(mulberry32(7), items), pick(mulberry32(7), items));
});

Deno.test("shuffle keeps items and does not mutate input", () => {
  const items = [1, 2, 3, 4, 5];
  const out = shuffle(mulberry32(3), items);
  assertEquals([...out].sort(), items);
  assertEquals(items, [1, 2, 3, 4, 5]);
});
