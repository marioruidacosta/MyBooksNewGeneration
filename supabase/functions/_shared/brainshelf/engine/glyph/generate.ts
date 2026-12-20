import { difficultyFor } from "../day.ts";
import { mulberry32, pick, seedFor, shuffle } from "../rng.ts";
import type { Difficulty, GeneratedPuzzle } from "../types.ts";
import { type Glyph, randomGlyph } from "./glyphs.ts";
import type { GlyphPublic, GlyphSecret } from "./judge.ts";
import { decodable } from "./solve.ts";
import { ADJECTIVES, NOT, NOUNS, VERBS } from "./words.ts";

export const MAX_GENERATION_TRIES = 200;
/** Draws allowed to find an unused glyph for one word; the glyph space is far larger than a puzzle's words. */
export const MAX_GLYPH_DRAWS = 1000;

const ORDERS = ["SVO", "SOV", "VSO", "VOS", "OSV", "OVS"] as const;

interface Shape {
  adjS: boolean;
  adjO: boolean;
  not: boolean;
}
interface Sentence {
  adjS?: string;
  S: string;
  not: boolean;
  V: string;
  adjO?: string;
  O: string;
}
interface Language {
  order: string;
  adjectiveAfterNoun: boolean;
  negationAfterVerb: boolean;
}

function english(s: Sentence): string[] {
  return [s.adjS, s.S, s.not ? NOT : undefined, s.V, s.adjO, s.O]
    .filter((w): w is string => w !== undefined);
}

/** The sentence's words in the invented language's order. */
function inventedOrder(s: Sentence, lang: Language): string[] {
  const nounPhrase = (noun: string, adj?: string) =>
    adj === undefined
      ? [noun]
      : lang.adjectiveAfterNoun
      ? [noun, adj]
      : [adj, noun];
  const parts: Record<string, string[]> = {
    S: nounPhrase(s.S, s.adjS),
    V: !s.not ? [s.V] : lang.negationAfterVerb ? [s.V, NOT] : [NOT, s.V],
    O: nounPhrase(s.O, s.adjO),
  };
  return [...lang.order].flatMap((x) => parts[x]);
}

/** One candidate puzzle, or null when its sentences repeat. */
function attempt(
  rng: () => number,
  date: string,
  difficulty: Difficulty,
): GeneratedPuzzle<GlyphPublic, GlyphSecret> | null {
  const adjectives = difficulty >= 3;
  const negation = difficulty >= 5;
  const lang: Language = {
    order: adjectives ? pick(rng, ORDERS) : "SVO",
    adjectiveAfterNoun: adjectives && rng() < 0.5,
    negationAfterVerb: negation && rng() < 0.5,
  };
  // A small vocabulary per puzzle, so words repeat across the examples.
  // At 4/2/3 about 1 try in 13 is decodable on the hardest days (5/3/3 needed
  // 1 in 35 and once hit the 200-try limit in a 3-year run).
  const nouns = shuffle(rng, NOUNS).slice(0, 4);
  const verbs = shuffle(rng, VERBS).slice(0, 2);
  const adjs = shuffle(rng, ADJECTIVES).slice(0, 3);

  const sentence = (shape: Shape): Sentence => {
    const [S, O] = shuffle(rng, nouns);
    const [adjS, adjO] = shuffle(rng, adjs);
    return {
      S,
      O,
      V: pick(rng, verbs),
      adjS: shape.adjS ? adjS : undefined,
      adjO: shape.adjO ? adjO : undefined,
      not: shape.not,
    };
  };
  const randomShape = (): Shape => ({
    adjS: adjectives && rng() < 0.5,
    adjO: adjectives && rng() < 0.5,
    not: negation && rng() < 0.5,
  });
  // From Wednesday the target always has at least one adjective.
  const targetShape: Shape = adjectives
    ? {
      ...pick(rng, [
        { adjS: true, adjO: false },
        { adjS: false, adjO: true },
        { adjS: true, adjO: true },
      ]),
      not: negation && rng() < 0.5,
    }
    : { adjS: false, adjO: false, not: false };

  const target = sentence(targetShape);
  // One example shares the target's shape, so its word order can be seen.
  const examples = shuffle(rng, [
    sentence(targetShape),
    sentence(randomShape()),
    sentence(randomShape()),
    sentence(randomShape()),
  ]);
  const all = [...examples, target];
  if (new Set(all.map((s) => english(s).join(" "))).size !== all.length) {
    return null;
  }

  const dictionary: Record<string, Glyph> = {};
  const used = new Set<Glyph>();
  for (const w of new Set(all.flatMap(english))) {
    let g = randomGlyph(rng);
    for (let draws = 1; used.has(g); draws++) {
      if (draws >= MAX_GLYPH_DRAWS) {
        throw new Error(`glyph: no unused glyph after ${MAX_GLYPH_DRAWS} draws for ${date}`);
      }
      g = randomGlyph(rng);
    }
    used.add(g);
    dictionary[w] = g;
  }
  const toGlyphs = (s: Sentence) =>
    inventedOrder(s, lang).map((w) => dictionary[w]);

  const answer = english(target);
  const decoys = shuffle(
    rng,
    [...new Set(examples.flatMap(english))].filter((w) => !answer.includes(w)),
  ).slice(0, 3);
  return {
    kind: "glyph",
    date,
    difficulty,
    public: {
      examples: examples.map((s) => ({
        glyphs: toGlyphs(s),
        english: english(s),
      })),
      target: toGlyphs(target),
      tiles: shuffle(rng, [...answer, ...decoys]),
    },
    secret: { answer, dictionary, ...lang },
  };
}

/** Four examples and a target; retries with the next salt until decodable. */
export function generateGlyph(
  date: string,
  key: string,
): GeneratedPuzzle<GlyphPublic, GlyphSecret> {
  const difficulty = difficultyFor(date);
  for (let salt = 0; salt < MAX_GENERATION_TRIES; salt++) {
    const rng = mulberry32(seedFor(key, date, "glyph", salt));
    const p = attempt(rng, date, difficulty);
    if (p !== null && decodable(p.public)) return p;
  }
  throw new Error(
    `glyph: no decodable puzzle for ${date} in ${MAX_GENERATION_TRIES} tries`,
  );
}
