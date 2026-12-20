export const MAX_FIRST_LINE_GUESSES = 6;
export const FIRST_LINE_MAX_CHARS = 300;

export interface FirstLineChoice {
  id: string;
  title: string;
  author: string;
}

/** What the app sees: the opening and every book it may guess. */
export interface FirstLinePublic {
  text: string;
  choices: FirstLineChoice[]; // every catalogue book, sorted by title
}

export interface FirstLineSecret {
  bookId: string;
  wikidata: string;
  title: string;
  author: string;
  year: number;
  text: string;
  clues: [string, string, string]; // initials, decade, country
}

/** At most 300 characters, cut at a word boundary, with "…" appended when cut. */
export function cutOpening(text: string): string {
  if (text.length <= FIRST_LINE_MAX_CHARS) return text;
  const head = text.slice(0, FIRST_LINE_MAX_CHARS);
  const end = /\s/.test(text[FIRST_LINE_MAX_CHARS])
    ? head.length
    : lastWhitespace(head);
  return `${(end > 0 ? head.slice(0, end) : head).trimEnd()}…`;
}

function lastWhitespace(s: string): number {
  for (let i = s.length - 1; i >= 0; i--) if (/\s/.test(s[i])) return i;
  return -1;
}

/** Clues visible: one per wrong guess, plus one if the hint came before the third clue; at most 3. */
export function cluesShown(wrong: number, hintAt: number | undefined): number {
  return Math.min(3, wrong + (hintAt !== undefined && hintAt < 3 ? 1 : 0));
}

/** The next unshown clue, or the author once all three clues are out. */
export function firstLineHint(s: FirstLineSecret, wrong: number): string {
  return wrong < 3 ? s.clues[wrong] : s.author;
}
