import { assertEquals } from "jsr:@std/assert@1";
import { answerRevealed, difficultyFor, scoringOpen, todayUtc } from "./day.ts";

Deno.test("Monday is 1, Sunday is 7", () => {
  assertEquals(difficultyFor("2026-12-14"), 1);
  assertEquals(difficultyFor("2026-12-20"), 7);
});

Deno.test("today is UTC", () =>
  assertEquals(todayUtc(new Date("2026-12-14T23:30:00-02:00")), "2026-12-15"));

Deno.test("scoring open until 00:10 next day", () => {
  assertEquals(
    scoringOpen("2026-12-14", new Date("2026-12-15T00:09:59Z")),
    true,
  );
  assertEquals(
    scoringOpen("2026-12-14", new Date("2026-12-15T00:10:00Z")),
    false,
  );
  assertEquals(
    scoringOpen("2026-12-15", new Date("2026-12-14T23:59:00Z")),
    false,
  );
});

Deno.test("answer revealed exactly when scoring closes", () => {
  const t = new Date("2026-12-15T00:10:00Z");
  assertEquals(answerRevealed("2026-12-14", t), !scoringOpen("2026-12-14", t));
  assertEquals(
    answerRevealed("2026-12-14", new Date("2026-12-15T00:09:59Z")),
    false,
  );
});

Deno.test("Tuesday to Saturday are 2 to 6", () => {
  assertEquals(
    ["2026-12-15", "2026-12-16", "2026-12-17", "2026-12-18", "2026-12-19"].map(difficultyFor),
    [2, 3, 4, 5, 6],
  );
});

Deno.test("week and year roll over: Sunday 7, then Monday 1", () => {
  assertEquals(difficultyFor("2026-12-20"), 7);
  assertEquals(difficultyFor("2026-12-21"), 1);
  assertEquals(difficultyFor("2026-12-31"), 4);
  assertEquals(difficultyFor("2027-01-01"), 5);
  assertEquals(difficultyFor("2027-01-03"), 7);
  assertEquals(difficultyFor("2027-01-04"), 1);
});
