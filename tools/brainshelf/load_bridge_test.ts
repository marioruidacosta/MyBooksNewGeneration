import { assertEquals } from "jsr:@std/assert@1";
import { batches, loadBridge, parseLinks, type BridgeSink } from "./load-bridge.ts";

Deno.test("batches splits in order, last one short", () => {
  assertEquals(batches([1, 2, 3, 4, 5], 2), [[1, 2], [3, 4], [5]]);
  assertEquals(batches([], 2), []);
});

Deno.test("parseLinks orders each pair a<b, drops blanks and self links", () => {
  assertEquals(parseLinks("b\ta\nc\td\n\nx\tx\n"), [["a", "b"], ["c", "d"]]);
  assertEquals(parseLinks("notab\ne\tf\r\n\tg\n"), [["e", "f"]]);
});

Deno.test("loadBridge writes words before links, 1000 per request", async () => {
  const calls: [string, number][] = [];
  const sink: BridgeSink = {
    upsertWords: (w) => (calls.push(["words", w.length]), Promise.resolve()),
    upsertLinks: (l) => (calls.push(["links", l.length]), Promise.resolve()),
  };
  const words = Array.from({ length: 2500 }, (_, i) => `w${i}`);
  const links: [string, string][] = Array.from({ length: 1001 }, (_, i) => [`a${i}`, `b${i}`]);
  await loadBridge(sink, words, links);
  assertEquals(calls, [["words", 1000], ["words", 1000], ["words", 500], ["links", 1000], ["links", 1]]);
});
