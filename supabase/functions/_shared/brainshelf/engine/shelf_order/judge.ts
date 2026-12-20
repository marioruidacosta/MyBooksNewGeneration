export const SHELF_SIZE = 5;
export const MAX_SHELF_TRIES = 4;

export interface ShelfCard {
  id: string;
  title: string;
  author: string;
}

/** What the app sees: the five books in the start order, never the correct one. */
export interface ShelfPublic {
  books: ShelfCard[];
}

export interface ShelfSecret {
  order: string[]; // book ids, oldest first
  years: Record<string, number>;
  wikidata: string[]; // same order as `order`
}

/** For each position, whether `order` holds the right book there. */
export function positionsRight(s: ShelfSecret, order: string[]): boolean[] {
  return s.order.map((id, i) => order[i] === id);
}

/** The first position (top down) that is wrong in `lastTry`, with the book that belongs there. */
export function shelfHint(
  s: ShelfSecret,
  lastTry: string[],
): { book: string; position: number } {
  const position = positionsRight(s, lastTry).indexOf(false);
  if (position < 0) throw new Error("shelfHint: the order is already correct");
  return { book: s.order[position], position };
}
