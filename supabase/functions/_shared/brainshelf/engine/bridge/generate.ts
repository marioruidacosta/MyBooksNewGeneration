import { difficultyFor } from "../day.ts";
import { mulberry32, pick, seedFor } from "../rng.ts";
import type { GeneratedPuzzle } from "../types.ts";
import type { MemoryGraph } from "./graph.ts";
import type { BridgePublic } from "./judge.ts";

export interface BridgeSecret {
  shortest: number;
  examplePath: string[];
}

const MIN_DEGREE = 10;
const MAX_CANDIDATES = 5000;

/**
 * Start and target are common words with at least 10 links, not directly
 * linked; their shortest path through common words is exactly 2 links on
 * Monday to Wednesday and 3 on Thursday to Sunday.
 */
export function generateBridge(
  date: string,
  g: MemoryGraph,
  key: string,
): GeneratedPuzzle<BridgePublic, BridgeSecret> {
  const difficulty = difficultyFor(date);
  const want = difficulty <= 3 ? 2 : 3;
  const rng = mulberry32(seedFor(key, date, "bridge"));
  const eligible = (w: string) =>
    g.common.has(w) && g.neighbours(w).length >= MIN_DEGREE;
  const pool = g.words().filter(eligible);

  for (let i = 0; i < MAX_CANDIDATES && pool.length > 0; i++) {
    const start = pick(rng, pool);
    const targets = [...g.distances(start, want, true)]
      .filter(([w, d]) => d === want && eligible(w) && !g.hasLinkSync(start, w))
      .map(([w]) => w)
      .sort();
    if (targets.length === 0) continue;
    const target = pick(rng, targets);
    const examplePath = g.shortestPath(start, target, want, true);
    if (examplePath === null || examplePath.length !== want + 1) continue;
    return {
      kind: "bridge",
      date,
      difficulty,
      public: { start, target, maxLinks: 4 },
      secret: { shortest: want, examplePath },
    };
  }
  throw new Error(
    `bridge: no pair with ${want} links found for ${date} after ${MAX_CANDIDATES} candidates`,
  );
}
