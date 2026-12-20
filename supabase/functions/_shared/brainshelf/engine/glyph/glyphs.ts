import { pick } from "../rng.ts";

/** A glyph is drawn on a 3×3 dot grid; bit i set means edge i is drawn. */
export type Glyph = number;

/**
 * The 20 edges as dot index pairs (dots 0..8 row-major): 6 horizontal row by
 * row, 6 vertical column by column, 4 "\" diagonals, then 4 "/" diagonals.
 */
export const EDGES: readonly [number, number][] = [
  [0, 1],
  [1, 2],
  [3, 4],
  [4, 5],
  [6, 7],
  [7, 8],
  [0, 3],
  [3, 6],
  [1, 4],
  [4, 7],
  [2, 5],
  [5, 8],
  [0, 4],
  [1, 5],
  [3, 7],
  [4, 8],
  [1, 3],
  [2, 4],
  [4, 6],
  [5, 7],
];

export function edgeCount(g: Glyph): number {
  let n = 0;
  for (let i = 0; i < EDGES.length; i++) if (g & (1 << i)) n++;
  return n;
}

function edgeIndexes(g: Glyph): number[] {
  return EDGES.map((_, i) => i).filter((i) => g & (1 << i));
}

function touches(dots: Set<number>, edge: number): boolean {
  return dots.has(EDGES[edge][0]) || dots.has(EDGES[edge][1]);
}

/** True when the drawn edges form one piece, joined at shared dots. */
export function connected(g: Glyph): boolean {
  const rest = edgeIndexes(g);
  if (rest.length === 0) return false;
  const dots = new Set(EDGES[rest.pop()!]);
  let grew = true;
  while (grew) {
    grew = false;
    for (let k = rest.length - 1; k >= 0; k--) {
      if (!touches(dots, rest[k])) continue;
      for (const d of EDGES[rest[k]]) dots.add(d);
      rest.splice(k, 1);
      grew = true;
    }
  }
  return rest.length === 0;
}

/** A connected glyph of 3–6 edges, grown one touching edge at a time. */
export function randomGlyph(rng: () => number): Glyph {
  const size = 3 + Math.floor(rng() * 4);
  const first = Math.floor(rng() * EDGES.length);
  let g = 1 << first;
  const dots = new Set(EDGES[first]);
  while (edgeCount(g) < size) {
    const next = pick(
      rng,
      EDGES.map((_, i) => i).filter((i) => !(g & (1 << i)) && touches(dots, i)),
    );
    g |= 1 << next;
    for (const d of EDGES[next]) dots.add(d);
  }
  return g;
}
