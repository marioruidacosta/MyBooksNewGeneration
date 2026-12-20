package com.mcosta.mybooks.brainshelf

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayJsonTest {
    // The same server replies the website's tests use: one copy, in web/src/brainshelf/api/fixtures.
    private fun fixture(name: String): String {
        var dir: java.io.File? = java.io.File(System.getProperty("user.dir")).absoluteFile
        while (dir != null && !java.io.File(dir, "web").isDirectory) dir = dir.parentFile
        return java.io.File(dir ?: error("project root not found"), "web/src/brainshelf/api/fixtures/$name").readText()
    }

    @Test fun `decodes today into three typed puzzles`() {
        val d = PlayJson.day(fixture("today.json"))
        assertEquals(3, d.puzzles.size)
        assertTrue(d.puzzles[0] is PuzzleView.SecretRule)
        assertTrue(d.puzzles[1] is PuzzleView.Glyph)
        assertTrue(d.puzzles[2] is PuzzleView.Bridge)
        val rule = d.puzzles[0] as PuzzleView.SecretRule
        assertEquals(5, rule.public.checkItems.size)
        assertEquals(0, rule.attempt.tests!!.size)
        assertEquals(0, (d.puzzles[1] as PuzzleView.Glyph).attempt.wrongTries)
        assertEquals(4, (d.puzzles[2] as PuzzleView.Bridge).public.maxLinks)
        assertEquals(Status.PLAYING, d.puzzles[2].attempt.status)
    }

    @Test fun `glyph hint is an object, rule hint is text`() {
        val g = PlayJson.action(fixture("hint_glyph.json"), Kind.GLYPH, "hint")
        assertEquals(Hint.GlyphHint(8385, "lion"), g.attempt.hint)
        assertNull(g.verdict)
        val t = PlayJson.action(fixture("hint_text.json"), Kind.SECRET_RULE, "hint")
        assertEquals(Hint.Text("Think about the letters."), t.attempt.hint)
    }

    @Test fun `bridge chain rejection keeps reason and at`() {
        val r = PlayJson.action(fixture("bridge_chain_rejected.json"), Kind.BRIDGE, "bridge_submit")
        assertEquals(Verdict.Chain(ok = false, links = null, reason = "broken_link", at = 2), r.verdict)
        val s = PlayJson.action(fixture("bridge_solved.json"), Kind.BRIDGE, "bridge_submit")
        assertEquals(Verdict.Chain(ok = true, links = 3, reason = null, at = null), s.verdict)
        assertIs<Explanation.Bridge>(s.attempt.explanation)
    }

    @Test fun `verdict follows the request action`() {
        assertEquals(Verdict.RuleTested("moss", true),
            PlayJson.action(fixture("rule_test.json"), Kind.SECRET_RULE, "rule_test").verdict)
        assertEquals(Verdict.Correct(true),
            PlayJson.action(fixture("classify.json"), Kind.SECRET_RULE, "rule_classify").verdict)
        assertEquals(Verdict.Correct(false),
            PlayJson.action(fixture("glyph_wrong.json"), Kind.GLYPH, "glyph_submit").verdict)
        assertEquals(Verdict.Link("unknown_word"),
            PlayJson.action(fixture("bridge_link.json"), Kind.BRIDGE, "bridge_link").verdict)
    }

    @Test fun `revealed give up carries the explanation`() {
        val r = PlayJson.action(fixture("gave_up_revealed.json"), Kind.SECRET_RULE, "give_up")
        assertEquals(Status.GAVE_UP, r.attempt.status)
        val e = r.attempt.explanation
        assertIs<Explanation.Rule>(e)
        assertEquals(5, e.answers.size)
    }

    @Test fun `glyph explanation decodes the dictionary`() {
        val text = """{"attempt":{"status":"failed","practice":true,"score":0,"hintUsed":false,"wrongTries":3,
            "explanation":{"kind":"glyph","answer":["a","b"],"dictionary":{"a":1,"b":2},"order":"svo"}}}"""
        val e = PlayJson.action(text, Kind.GLYPH, "glyph_submit").attempt.explanation
        assertEquals(Explanation.Glyph(listOf("a", "b"), mapOf("a" to 1, "b" to 2), "svo"), e)
    }

    @Test fun `unknown fields are ignored`() {
        val obj = Json.parseToJsonElement(fixture("today.json")).jsonObject
        val extended = JsonObject(obj + ("future" to JsonPrimitive("x"))).toString()
        assertEquals(3, PlayJson.day(extended).puzzles.size)
    }

    @Test fun `a day skips puzzles of a kind this app does not know`() {
        val obj = Json.parseToJsonElement(fixture("today.json")).jsonObject
        val unknown = Json.parseToJsonElement(
            """{"kind":"books_quiz","difficulty":3,"public":{"count":5},"attempt":{"status":"playing","practice":false,"score":0,"hintUsed":false}}""",
        )
        val puzzles = kotlinx.serialization.json.JsonArray(obj["puzzles"]!!.let { it as kotlinx.serialization.json.JsonArray } + unknown)
        val d = PlayJson.day(JsonObject(obj + ("puzzles" to puzzles)).toString())
        assertEquals(listOf(PuzzleView.SecretRule::class, PuzzleView.Glyph::class, PuzzleView.Bridge::class), d.puzzles.map { it::class })
    }

    @Test fun `malformed verdicts throw SerializationException`() {
        val head = """{"attempt":{"status":"playing","practice":false,"score":0,"hintUsed":false}"""
        for ((action, verdict) in listOf(
            "rule_test" to """{"item":"x"}""",
            "rule_test" to """{"item":"x","fits":"yes"}""",
            "rule_classify" to """{}""",
            "bridge_link" to """{}""",
            "bridge_submit" to """{"links":2}""",
        )) {
            assertFailsWith<kotlinx.serialization.SerializationException>("$action $verdict") {
                PlayJson.action("$head,\"verdict\":$verdict}", Kind.BRIDGE, action)
            }
        }
        assertFailsWith<kotlinx.serialization.SerializationException> { PlayJson.action("{}", Kind.BRIDGE, "hint") }
        assertFailsWith<kotlinx.serialization.SerializationException> { PlayJson.action("[]", Kind.BRIDGE, "hint") }
    }

    @Test fun `decodes a five-puzzle day`() {
        val d = PlayJson.day(fixture("day-five.json"))
        assertEquals(
            listOf(PuzzleView.SecretRule::class, PuzzleView.Glyph::class, PuzzleView.Bridge::class,
                PuzzleView.FirstLine::class, PuzzleView.ShelfOrder::class),
            d.puzzles.map { it::class },
        )
        val fl = d.puzzles[3] as PuzzleView.FirstLine
        assertEquals(2, fl.public.choices.size)
        assertEquals(BookChoice("Q2", "Jane Eyre", "Charlotte Bront\u00eb"), fl.public.choices[1])
        assertEquals(listOf("Q2"), fl.attempt.guesses)
        assertEquals(listOf("J. A."), fl.attempt.clues)
        val sh = d.puzzles[4] as PuzzleView.ShelfOrder
        assertEquals(ShelfCard("a", "A", "X"), sh.public.books[0])
        assertEquals(listOf(ShelfTry(listOf("b", "a"), listOf(false, true))), sh.attempt.tries)
    }

    @Test fun `decodes a three-puzzle day`() {
        val d = PlayJson.day(fixture("day-three.json"))
        assertEquals(3, d.puzzles.size)
        assertTrue(d.puzzles.none { it is PuzzleView.FirstLine || it is PuzzleView.ShelfOrder })
    }

    @Test fun `unknown or broken hint shapes throw SerializationException`() {
        val head = """{"attempt":{"status":"playing","practice":false,"score":0,"hintUsed":true,"hint":"""
        for (hint in listOf(
            """{"x":1}""",
            """{"book":"b"}""",
            """{"book":"b","position":"two"}""",
            """{"glyph":7}""",
            """[]""",
        )) {
            assertFailsWith<kotlinx.serialization.SerializationException>(hint) {
                PlayJson.action("$head$hint}}", Kind.SHELF_ORDER, "hint")
            }
        }
        val unknown = assertFailsWith<kotlinx.serialization.SerializationException> {
            PlayJson.json.decodeFromString(HintSerializer, """{"x":1}""")
        }
        assertEquals("unknown hint shape", unknown.message)
    }

    @Test fun `decodes lock hint`() {
        val r = PlayJson.action(fixture("hint_lock.json"), Kind.SHELF_ORDER, "hint")
        assertEquals(Hint.Lock("b", 2), r.attempt.hint)
    }

    @Test fun `decodes shelf verdict`() {
        val r = PlayJson.action(fixture("shelf_wrong.json"), Kind.SHELF_ORDER, "shelf_submit")
        assertEquals(Verdict.Shelf(false, listOf(false, true)), r.verdict)
    }

    @Test fun `decodes first line explanation`() {
        val r = PlayJson.action(fixture("first_line_solved.json"), Kind.FIRST_LINE, "first_line_guess")
        assertEquals(Verdict.Correct(true), r.verdict)
        assertEquals(Explanation.FirstLine("Pride and Prejudice", "Jane Austen", 1813, "It is a truth universally acknowledged"),
            r.attempt.explanation)
    }

    @Test fun `decodes shelf explanation`() {
        val r = PlayJson.action(fixture("shelf_solved.json"), Kind.SHELF_ORDER, "shelf_submit")
        assertEquals(Explanation.Shelf(listOf(ShelfYear("a", "A", "X", 1800), ShelfYear("b", "B", "Y", 1900))),
            r.attempt.explanation)
    }
}
