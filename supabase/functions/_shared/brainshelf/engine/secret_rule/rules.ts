export type Domain = "word" | "number";

export interface Rule {
  id: string;
  domain: Domain;
  tier: 1 | 2 | 3;
  hint: string;
  explanation: string;
  fits(item: string): boolean;
}

const VOWELS = "aeiou";
const vowelCount = (w: string) =>
  [...w].filter((c) => VOWELS.includes(c)).length;
const digits = (n: string) => [...n].map(Number);
const isPrime = (n: number) => {
  if (n < 2) return false;
  for (let i = 2; i * i <= n; i++) if (n % i === 0) return false;
  return true;
};

export const RULES: readonly Rule[] = [
  {
    id: "double_letter",
    domain: "word",
    tier: 1,
    hint: "Look at how the letters sit next to each other.",
    explanation: "The word contains the same letter twice in a row.",
    fits: (w) => /(.)\1/.test(w),
  },
  {
    id: "same_first_last",
    domain: "word",
    tier: 1,
    hint: "Compare the two ends of each word.",
    explanation: "The word starts and ends with the same letter.",
    fits: (w) => w[0] === w[w.length - 1],
  },
  {
    id: "even_length",
    domain: "word",
    tier: 1,
    hint: "Count the letters.",
    explanation: "The word has an even number of letters.",
    fits: (w) => w.length % 2 === 0,
  },
  {
    id: "starts_with_vowel",
    domain: "word",
    tier: 1,
    hint: "Look at the very first letter.",
    explanation: "The word starts with a vowel (a, e, i, o or u).",
    fits: (w) => VOWELS.includes(w[0]),
  },
  {
    id: "no_letter_e",
    domain: "word",
    tier: 2,
    hint: "Think about one particular letter that is missing.",
    explanation: "The word does not contain the letter E.",
    fits: (w) => !w.includes("e"),
  },
  {
    id: "exactly_two_vowels",
    domain: "word",
    tier: 2,
    hint: "Count the vowels.",
    explanation: "The word has exactly two vowels (a, e, i, o, u).",
    fits: (w) => vowelCount(w) === 2,
  },
  {
    id: "first_before_last",
    domain: "word",
    tier: 2,
    hint: "Compare the first and last letters in the alphabet.",
    explanation:
      "The first letter comes earlier in the alphabet than the last letter.",
    fits: (w) => w[0] < w[w.length - 1],
  },
  {
    id: "letters_in_order",
    domain: "word",
    tier: 3,
    hint: "Read the letters from left to right and watch the alphabet.",
    explanation:
      'The letters never go backwards in the alphabet, like in "almost".',
    fits: (w) => [...w].every((c, i) => i === 0 || w[i - 1] <= c),
  },
  {
    id: "digit_sum_even",
    domain: "number",
    tier: 1,
    hint: "Add the digits together.",
    explanation: "The digits add up to an even number.",
    fits: (n) => digits(n).reduce((a, b) => a + b, 0) % 2 === 0,
  },
  {
    id: "contains_7",
    domain: "number",
    tier: 1,
    hint: "Look at the digits one by one.",
    explanation: "The number contains the digit 7.",
    fits: (n) => n.includes("7"),
  },
  {
    id: "divisible_by_3",
    domain: "number",
    tier: 2,
    hint: "Think about division.",
    explanation: "The number is divisible by 3.",
    fits: (n) => Number(n) % 3 === 0,
  },
  {
    id: "palindrome",
    domain: "number",
    tier: 2,
    hint: "Read the number backwards.",
    explanation: "The number reads the same forwards and backwards.",
    fits: (n) => n === [...n].reverse().join(""),
  },
  {
    id: "digits_increasing",
    domain: "number",
    tier: 3,
    hint: "Each digit has a relationship with the one before it.",
    explanation: "Each digit is larger than the digit before it.",
    fits: (n) => digits(n).every((d, i, a) => i === 0 || a[i - 1] < d),
  },
  {
    id: "prime",
    domain: "number",
    tier: 3,
    hint: "Think about what the number can be divided by.",
    explanation: "The number is prime: only 1 and itself divide it.",
    fits: (n) => isPrime(Number(n)),
  },
];

/** Trim + lowercase; word: 1-15 letters a-z; number: 1-4 digits, leading zeros stripped. Else null. */
export function normalizeItem(domain: Domain, raw: string): string | null {
  const s = raw.trim().toLowerCase();
  if (domain === "word") return /^[a-z]{1,15}$/.test(s) ? s : null;
  if (!/^\d{1,4}$/.test(s)) return null;
  return String(Number(s));
}
