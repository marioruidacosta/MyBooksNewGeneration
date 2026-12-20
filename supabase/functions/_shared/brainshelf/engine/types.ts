export type Kind =
  | "secret_rule"
  | "glyph"
  | "bridge"
  | "first_line"
  | "shelf_order"
  | "books_quiz";
/** The six kinds in their fixed display order. */
export const KINDS: readonly Kind[] = [
  "secret_rule",
  "glyph",
  "bridge",
  "first_line",
  "shelf_order",
  "books_quiz",
];
export type Difficulty = 1 | 2 | 3 | 4 | 5 | 6 | 7; // Monday 1 … Sunday 7
export type FameTier = 1 | 2 | 3;
/** Book fame tier by weekday difficulty: 1-2 -> 1, 3-5 -> 2, 6-7 -> 3. */
export function tierFor(d: Difficulty): FameTier {
  return d <= 2 ? 1 : d <= 5 ? 2 : 3;
}
export interface GeneratedPuzzle<P, S> {
  kind: Kind;
  date: string;
  difficulty: Difficulty;
  public: P;
  secret: S;
}
export type Status = "playing" | "solved" | "failed" | "gave_up";
