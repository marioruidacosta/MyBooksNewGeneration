import { assert, assertEquals } from "jsr:@std/assert@1";
import { mulberry32 } from "../rng.ts";
import { connected, edgeCount, EDGES, randomGlyph } from "./glyphs.ts";

Deno.test("20 edges in the documented order", () => {
  assertEquals(EDGES.length, 20);
  assertEquals(EDGES[0], [0, 1]); // first horizontal
  assertEquals(EDGES[5], [7, 8]); // last horizontal
  assertEquals(EDGES[6], [0, 3]); // first vertical
  assertEquals(EDGES[11], [5, 8]); // last vertical
  assertEquals(EDGES[12], [0, 4]); // first "\"
  assertEquals(EDGES[16], [1, 3]); // first "/"
  assertEquals(new Set(EDGES.map((e) => e.join("-"))).size, 20);
  for (const [a, b] of EDGES) {
    assert(a < b && a >= 0 && b <= 8);
    const [ra, ca, rb, cb] = [
      Math.floor(a / 3),
      a % 3,
      Math.floor(b / 3),
      b % 3,
    ];
    assert(Math.abs(ra - rb) <= 1 && Math.abs(ca - cb) <= 1, `${a}-${b}`);
  }
});

Deno.test("edgeCount and connected", () => {
  assertEquals(edgeCount(0), 0);
  assertEquals(edgeCount(0b111), 3);
  assert(connected(0b11)); // 0-1, 1-2
  assert(!connected(0b101)); // 0-1 and 3-4 share no dot
  assert(connected((1 << 0) | (1 << 6) | (1 << 7))); // 0-1, 0-3, 3-6
  assert(!connected((1 << 12) | (1 << 16))); // "\" and "/" cross but share no dot
});

Deno.test("glyphs are connected with 3–6 edges", () => {
  const rng = mulberry32(42);
  const sizes = new Set<number>();
  for (let i = 0; i < 500; i++) {
    const g = randomGlyph(rng);
    assert(edgeCount(g) >= 3 && edgeCount(g) <= 6, String(g));
    assert(connected(g), String(g));
    assert(g < 1 << 20);
    sizes.add(edgeCount(g));
  }
  assertEquals([...sizes].sort(), [3, 4, 5, 6]);
});
