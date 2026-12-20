import { assertEquals } from "jsr:@std/assert@1";
import { decadeLabel, normalizeSearch } from "./books.ts";

Deno.test("normalizeSearch folds case, accents and punctuation", () => {
  assertEquals(
    normalizeSearch("  Bront\u00eb, Charlotte "),
    "bronte charlotte",
  );
});

Deno.test("decadeLabel", () => {
  assertEquals(decadeLabel(1813), "1810s");
  assertEquals(decadeLabel(1900), "1900s");
});
