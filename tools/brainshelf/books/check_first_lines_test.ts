import { assertEquals } from "jsr:@std/assert@1";
import {
  normaliseForMatch,
  OPENING_SHARE,
  openingFound,
  stripGutenbergHeader,
} from "./check-first-lines.ts";

Deno.test("normalises quotes and spaces", () => {
  assertEquals(
    normaliseForMatch(
      "  \u201CWell,\u201D said\r\n  _Mr._ Bennet,\u00A0\u2018no.\u2019 ",
    ),
    "\"well,\" said mr. bennet, 'no.'",
  );
  assertEquals(normaliseForMatch("it was\n\nthe best"), "it was the best");
  assertEquals(
    normaliseForMatch("MARLEY was dead"),
    normaliseForMatch("Marley was dead"),
  );
  assertEquals(
    normaliseForMatch("way--in short"),
    normaliseForMatch("way\u2014in short"),
  );
  assertEquals(
    normaliseForMatch("were-- Flopsy"),
    normaliseForMatch("were\u2014Flopsy"),
  );
});

Deno.test("stripGutenbergHeader keeps only the body", () => {
  const raw =
    "Title: X\r\n*** START OF THE PROJECT GUTENBERG EBOOK X ***\r\nBody line.\r\n" +
    "*** END OF THE PROJECT GUTENBERG EBOOK X ***\r\nLicence.";
  assertEquals(stripGutenbergHeader(raw).trim(), "Body line.");
  assertEquals(stripGutenbergHeader("No markers here."), "No markers here.");
});

Deno.test("opening must sit in the first quarter of the body", () => {
  assertEquals(OPENING_SHARE, 0.25);
  const opening = "Call me Ishmael.";
  const rest = (n: number) => " " + "y".repeat(n);
  const pre = (n: number) => "x".repeat(n) + " ";
  assertEquals(
    openingFound(
      "CHAPTER 1.\r\n\r\nCall me\r\nIshmael. Some years ago" + rest(200),
      opening,
    ),
    true,
  );
  assertEquals(openingFound("No such line here.", opening), false);
  // a long preface is fine while the opening ends within the first 25%
  assertEquals(
    openingFound(pre(50_000) + opening + rest(160_000), opening),
    true,
  );
  assertEquals(
    openingFound(pre(50_000) + opening + rest(100_000), opening),
    false,
  );
  // the whole opening must fit inside the quarter, not just its start
  const body = pre(100 - opening.length - 1 + 5) + opening + rest(299 - 5);
  assertEquals(normaliseForMatch(body).length, 400);
  assertEquals(openingFound(body, opening), false);
  assertEquals(
    openingFound(pre(100 - opening.length - 1) + opening + rest(299), opening),
    true,
  );
});
