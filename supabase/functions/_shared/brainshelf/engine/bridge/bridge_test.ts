import { assert, assertEquals, assertFalse, assertThrows } from "jsr:@std/assert@1";
import { difficultyFor } from "../day.ts";
import { scoreBridge } from "../score.ts";
import { loadGraph, MemoryGraph, parseLinkLines } from "./graph.ts";
import { generateBridge } from "./generate.ts";
import { TEST_SEED_KEY as K } from "../testing.ts";
import {
  bridgeHint,
  type BridgePublic,
  judgeChain,
  judgeLink,
} from "./judge.ts";

const g = new MemoryGraph([
  ["ocean", "wave"],
  ["hand", "wave"],
  ["hand", "piano"],
  ["ocean", "water"],
  ["water", "wave"],
  ["piano", "music"],
  ["music", "wave"],
]);
const pub: BridgePublic = { start: "ocean", target: "piano", maxLinks: 4 };

const t0 = performance.now();
const bigPromise = loadGraph("data");
const big = await bigPromise;
const loadMs = Math.round(performance.now() - t0);
console.log(`big graph loaded in ${loadMs} ms`);

function days(start: string, count: number): string[] {
  const t = Date.parse(`${start}T00:00:00Z`);
  return Array.from(
    { length: count },
    (_, i) => new Date(t + i * 86_400_000).toISOString().slice(0, 10),
  );
}

Deno.test("graph basics", () => {
  assertEquals(g.neighbours("hand").sort(), ["piano", "wave"]);
  assertEquals(g.neighbours("zzz"), []);
  assertEquals(g.shortestPath("ocean", "piano", 4)?.length, 4);
  assertEquals(g.shortestPath("ocean", "piano", 2), null);
  assertEquals(g.shortestPath("ocean", "ocean", 4), ["ocean"]);
});

Deno.test("shortestPath onlyCommon skips uncommon words", () => {
  const c = new MemoryGraph(
    [["a", "x"], ["x", "b"], ["a", "m"], ["m", "n"], ["n", "b"]],
    ["a", "b", "m", "n"],
  );
  assertEquals(c.shortestPath("a", "b", 4)?.length, 3);
  assertEquals(c.shortestPath("a", "b", 4, true), ["a", "m", "n", "b"]);
  assertEquals(c.shortestPath("a", "b", 2, true), null);
});

Deno.test("valid 3-link chain", async () =>
  assertEquals(await judgeChain(g, pub, ["ocean", "wave", "hand", "piano"]), {
    ok: true,
    links: 3,
  }));

Deno.test("case and spaces normalised", async () =>
  assertEquals(
    (await judgeChain(g, pub, [" Ocean", "WAVE", "hand", "piano"])).ok,
    true,
  ));

Deno.test("more than 4 links", async () =>
  assertEquals(
    await judgeChain(g, pub, [
      "ocean",
      "water",
      "wave",
      "music",
      "piano",
      "hand",
    ]),
    { ok: false, reason: "too_long" },
  ));

Deno.test("exactly 4 links is allowed", async () =>
  assertEquals(
    await judgeChain(g, pub, ["ocean", "water", "wave", "music", "piano"]),
    { ok: true, links: 4 },
  ));

Deno.test("must start at start and end at target", async () => {
  assertEquals(await judgeChain(g, pub, ["wave", "hand", "piano"]), {
    ok: false,
    reason: "wrong_ends",
  });
  assertEquals(await judgeChain(g, pub, ["ocean", "wave", "hand"]), {
    ok: false,
    reason: "wrong_ends",
  });
  assertEquals(await judgeChain(g, pub, []), {
    ok: false,
    reason: "wrong_ends",
  });
  assertEquals(await judgeChain(g, pub, ["ocean"]), {
    ok: false,
    reason: "wrong_ends",
  });
});

Deno.test("repeated word", async () => {
  const r = await judgeChain(g, pub, [
    "ocean",
    "wave",
    "ocean",
    "wave",
    "piano",
  ]);
  assertEquals(r.ok, false);
  assertEquals((r as { reason: string }).reason, "repeated_word");
});

Deno.test("target used mid-chain", async () =>
  assertEquals(
    await judgeChain(g, pub, ["ocean", "piano", "hand", "piano"]),
    { ok: false, reason: "repeated_word", at: 3 },
  ));

Deno.test("start used mid-chain", async () =>
  assertEquals(
    await judgeChain(g, pub, ["ocean", "wave", "ocean", "water", "piano"]),
    { ok: false, reason: "repeated_word", at: 2 },
  ));

Deno.test("unknown word in chain", async () =>
  assertEquals(
    await judgeChain(g, pub, ["ocean", "waves", "hand", "piano"]),
    { ok: false, reason: "unknown_word", at: 1 },
  ));

Deno.test("broken link reports position", async () =>
  assertEquals(
    await judgeChain(g, pub, ["ocean", "hand", "piano"]),
    { ok: false, reason: "broken_link", at: 0 },
  ));

Deno.test("judgeLink verdicts", async () => {
  assertEquals(await judgeLink(g, "ocean", "wave"), "valid");
  assertEquals(await judgeLink(g, " WAVE", "Ocean "), "valid");
  assertEquals(await judgeLink(g, "ocean", "piano"), "invalid");
  assertEquals(await judgeLink(g, "wave", "waves"), "unknown_word");
  assertEquals(await judgeLink(g, "", "wave"), "unknown_word");
  assertEquals(await judgeLink(g, "007", "wave"), "unknown_word");
  assertEquals(await judgeLink(g, "café", "wave"), "unknown_word");
});

Deno.test("hint is the second word of the example path", () =>
  assertEquals(bridgeHint({ shortest: 2, examplePath: ["a", "b", "c"] }), "b"));

Deno.test("bridge scores", () => {
  assertEquals(
    scoreBridge({ status: "solved", links: 3, shortest: 3, hintUsed: false }),
    100,
  );
  assertEquals(
    scoreBridge({ status: "solved", links: 4, shortest: 3, hintUsed: false }),
    80,
  );
  assertEquals(
    scoreBridge({ status: "solved", links: 4, shortest: 2, hintUsed: false }),
    60,
  );
  assertEquals(
    scoreBridge({ status: "solved", links: 3, shortest: 3, hintUsed: true }),
    70,
  );
  assertEquals(
    scoreBridge({ status: "solved", links: 2, shortest: 3, hintUsed: false }),
    100,
  );
  assertEquals(
    scoreBridge({ status: "gave_up", links: 0, shortest: 3, hintUsed: false }),
    0,
  );
});

Deno.test("big graph: loaded with common words", () => {
  assert(big.common.size > 10000);
  assert(big.neighbours("water").length > 10);
});

Deno.test("60 days generate: common, bounded difficulty, deterministic", () => {
  for (const d of days("2026-12-14", 60)) {
    const p = generateBridge(d, big, K);
    const { start, target } = p.public;
    assertEquals(p.kind, "bridge");
    assertEquals(p.date, d);
    assertEquals(p.public.maxLinks, 4);
    assertEquals(Object.keys(p.public).sort(), ["maxLinks", "start", "target"]);
    assertEquals(p.secret.shortest, difficultyFor(d) <= 3 ? 2 : 3);
    assertEquals(p.secret.examplePath.length, p.secret.shortest + 1);
    assertEquals(p.secret.examplePath[0], start);
    assertEquals(p.secret.examplePath.at(-1), target);
    for (const w of [start, target, ...p.secret.examplePath]) {
      assert(big.common.has(w), `${d}: ${w} not common`);
    }
    assert(big.neighbours(start).length >= 10, d);
    assert(big.neighbours(target).length >= 10, d);
    assertFalse(big.hasLinkSync(start, target), d);
    assertEquals(generateBridge(d, big, K), p);
  }
});

Deno.test("Monday pair is 2 links apart and not adjacent", () => {
  const p = generateBridge("2026-12-14", big, K);
  assertEquals(p.secret.shortest, 2);
});

Deno.test("generation errors clearly when no pair exists", () => {
  let threw = false;
  try {
    generateBridge("2026-12-14", g, K);
  } catch (e) {
    threw = true;
    assert((e as Error).message.includes("bridge"));
  }
  assert(threw);
});

Deno.test("unknown word is reported before a repeated one; repeats carry at", async () => {
  assertEquals(
    await judgeChain(g, pub, ["ocean", "wave", "wave", "zzz", "piano"]),
    { ok: false, reason: "unknown_word", at: 3 },
  );
  assertEquals(
    await judgeChain(g, pub, ["ocean", "wave", "ocean", "wave", "piano"]),
    { ok: false, reason: "repeated_word", at: 2 },
  );
});

Deno.test("players may link through uncommon words (judging uses the full graph)", async () => {
  const c = new MemoryGraph(
    [["ocean", "kelp"], ["kelp", "piano"]],
    ["ocean", "piano"],
  );
  assertFalse(c.common.has("kelp"));
  assertEquals(await judgeChain(c, pub, ["ocean", "kelp", "piano"]), { ok: true, links: 2 });
});

Deno.test("scoreBridge never pays for fewer than one link", () => {
  assertEquals(scoreBridge({ status: "solved", links: 0, shortest: 2, hintUsed: false }), 0);
  assertEquals(scoreBridge({ status: "solved", links: Number.NaN, shortest: 2, hintUsed: false }), 0);
});

Deno.test("generation gives up after MAX_CANDIDATES when no pair is far enough apart", () => {
  // a clique of 11 common words: degree 10 each, every pair 1 link apart, none at 2
  const names = Array.from({ length: 11 }, (_, i) => `w${String.fromCharCode(97 + i)}`);
  const links: [string, string][] = [];
  for (let i = 0; i < names.length; i++) {
    for (let j = i + 1; j < names.length; j++) links.push([names[i], names[j]]);
  }
  assertThrows(() => generateBridge("2026-12-14", new MemoryGraph(links), K), Error, "after 5000 candidates");
});

Deno.test("hasLinkSync finds every neighbour of a hub and nothing else", () => {
  const n = big.neighbours("water");
  for (const w of n) assert(big.hasLinkSync("water", w), w);
  assertFalse(big.hasLinkSync("water", "zzzz"));
  assertFalse(big.hasLinkSync("zzzz", "water"));
});

Deno.test("link lines: tab-less, blank and half-empty lines are skipped", () => {
  assertEquals(parseLinkLines("a\tb\nnotab\n\n\tc\nd\t\ne\tf\r\n"), [["a", "b"], ["e", "f"]]);
});
