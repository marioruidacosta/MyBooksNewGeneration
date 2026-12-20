import { assertEquals } from "jsr:@std/assert@1";
import {
  scoreFirstLine,
  scoreGlyph,
  scoreSecretRule,
  scoreShelfOrder,
} from "./score.ts";
import { tierFor } from "./types.ts";

Deno.test("scores", () => {
  assertEquals(
    scoreSecretRule({ status: "solved", tests: 3, hintUsed: false }),
    100,
  );
  assertEquals(
    scoreSecretRule({ status: "solved", tests: 0, hintUsed: false }),
    100,
  );
  assertEquals(
    scoreSecretRule({ status: "solved", tests: 9, hintUsed: false }),
    70,
  );
  assertEquals(
    scoreSecretRule({ status: "solved", tests: 40, hintUsed: false }),
    40,
  );
  assertEquals(
    scoreSecretRule({ status: "solved", tests: 3, hintUsed: true }),
    70,
  );
  assertEquals(
    scoreSecretRule({ status: "solved", tests: 40, hintUsed: true }),
    28,
  );
  assertEquals(
    scoreSecretRule({ status: "failed", tests: 2, hintUsed: false }),
    20,
  );
  assertEquals(
    scoreSecretRule({ status: "gave_up", tests: 2, hintUsed: false }),
    0,
  );
  assertEquals(
    scoreSecretRule({ status: "playing", tests: 2, hintUsed: false }),
    0,
  );
});

Deno.test("glyph scores", () => {
  assertEquals(
    scoreGlyph({ status: "solved", wrongTries: 0, hintUsed: false }),
    100,
  );
  assertEquals(
    scoreGlyph({ status: "solved", wrongTries: 4, hintUsed: false }),
    20,
  );
  assertEquals(
    scoreGlyph({ status: "solved", wrongTries: 1, hintUsed: true }),
    56,
  );
  assertEquals(
    scoreGlyph({ status: "solved", wrongTries: 4, hintUsed: true }),
    14,
  );
  assertEquals(
    scoreGlyph({ status: "failed", wrongTries: 5, hintUsed: false }),
    0,
  );
  assertEquals(
    scoreGlyph({ status: "gave_up", wrongTries: 2, hintUsed: false }),
    0,
  );
  assertEquals(
    scoreGlyph({ status: "playing", wrongTries: 0, hintUsed: false }),
    0,
  );
});

Deno.test("scoreFirstLine", () => {
  const f = (
    status: "solved" | "failed" | "gave_up" | "playing",
    wrongGuesses: number,
    hintUsed = false,
  ) => scoreFirstLine({ status, wrongGuesses, hintUsed });
  assertEquals(f("solved", 0), 100);
  assertEquals(f("solved", 1), 85);
  assertEquals(f("solved", 5), 25);
  assertEquals(f("solved", 0, true), 70);
  assertEquals(f("solved", 5, true), 18);
  assertEquals(f("failed", 6), 0);
  assertEquals(f("gave_up", 2), 0);
  assertEquals(f("playing", 0), 0);
  assertEquals(f("solved", -1), 0);
  assertEquals(f("solved", NaN), 0);
});

Deno.test("scoreShelfOrder", () => {
  const f = (
    status: "solved" | "failed" | "gave_up" | "playing",
    tries: number,
    hintUsed = false,
  ) => scoreShelfOrder({ status, tries, hintUsed });
  assertEquals([1, 2, 3, 4].map((t) => f("solved", t)), [100, 80, 60, 40]);
  assertEquals(f("solved", 1, true), 70);
  assertEquals(f("failed", 4), 0);
  assertEquals(f("gave_up", 2), 0);
  assertEquals(f("solved", 0), 0);
  assertEquals(f("solved", 5), 0);
});

Deno.test("tierFor", () => {
  assertEquals(([1, 2, 3, 4, 5, 6, 7] as const).map(tierFor), [
    1,
    1,
    2,
    2,
    2,
    3,
    3,
  ]);
});
