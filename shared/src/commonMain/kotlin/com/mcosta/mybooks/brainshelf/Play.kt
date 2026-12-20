package com.mcosta.mybooks.brainshelf

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonClassDiscriminator
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
enum class Kind {
    @SerialName("secret_rule") SECRET_RULE,
    @SerialName("glyph") GLYPH,
    @SerialName("bridge") BRIDGE,
    @SerialName("first_line") FIRST_LINE,
    @SerialName("shelf_order") SHELF_ORDER,
    @SerialName("books_quiz") BOOKS_QUIZ,
}

@Serializable
enum class Status {
    @SerialName("playing") PLAYING,
    @SerialName("solved") SOLVED,
    @SerialName("failed") FAILED,
    @SerialName("gave_up") GAVE_UP,
}

@Serializable
data class RuleTest(val item: String, val fits: Boolean)

@Serializable
data class SecretRulePublic(val domain: String, val examples: List<RuleTest>, val checkItems: List<String>)

@Serializable
data class GlyphExample(val glyphs: List<Int>, val english: List<String>)

@Serializable
data class GlyphPublic(val examples: List<GlyphExample>, val target: List<Int>, val tiles: List<String>)

@Serializable
data class BridgePublic(val start: String, val target: String, val maxLinks: Int)

@Serializable
data class BookChoice(val id: String, val title: String, val author: String)

@Serializable
data class FirstLinePublic(val text: String, val choices: List<BookChoice>)

@Serializable
data class ShelfCard(val id: String, val title: String, val author: String)

@Serializable
data class ShelfPublic(val books: List<ShelfCard>)

@Serializable
data class ShelfTry(val order: List<String>, val positions: List<Boolean>)

/** Books Quiz: only how many questions and their kinds; each question arrives when it is shown. */
@Serializable
data class BooksQuizPublic(val count: Int, val kinds: List<String>)

/** A question already over; [choice] is null when the time ran out or the player gave up. */
@Serializable
data class QuizAnswered(
    val prompt: String,
    val choices: List<String>,
    val choice: Int? = null,
    val answer: Int,
    val correct: Boolean,
    val timedOut: Boolean,
    val hinted: Boolean,
    val fact: String,
)

/** The question on screen; [secondsLeft] is the server's clock, [removed] the choices 50:50 took away. */
@Serializable
data class QuizCurrent(val index: Int, val prompt: String, val choices: List<String>, val secondsLeft: Int, val removed: List<Int>)

@Serializable
data class QuizProgress(val answered: List<QuizAnswered>, val current: QuizCurrent? = null)

@Serializable
data class QuizSolution(val prompt: String, val choices: List<String>, val answer: Int, val fact: String)

@Serializable
data class ShelfYear(val id: String, val title: String, val author: String, val year: Int)

/**
 * A hint is a plain sentence (Secret Rule, Bridge, First Line), a glyph with its meaning (Glyph),
 * or a book locked into its place (Shelf Order).
 */
@Serializable(with = HintSerializer::class)
sealed interface Hint {
    data class Text(val text: String) : Hint
    data class GlyphHint(val glyph: Int, val meaning: String) : Hint
    data class Lock(val book: String, val position: Int) : Hint
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("kind")
sealed interface Explanation {
    @Serializable @SerialName("secret_rule")
    data class Rule(val rule: String, val answers: List<Boolean>) : Explanation

    @Serializable @SerialName("glyph")
    data class Glyph(val answer: List<String>, val dictionary: Map<String, Int>, val order: String) : Explanation

    @Serializable @SerialName("bridge")
    data class Bridge(val examplePath: List<String>) : Explanation

    @Serializable @SerialName("first_line")
    data class FirstLine(val title: String, val author: String, val year: Int, val text: String) : Explanation

    @Serializable @SerialName("shelf_order")
    data class Shelf(val books: List<ShelfYear>) : Explanation

    @Serializable @SerialName("books_quiz")
    data class BooksQuiz(val questions: List<QuizSolution>) : Explanation
}

@Serializable
data class AttemptView(
    val status: Status,
    val practice: Boolean,
    val score: Int,
    val hintUsed: Boolean,
    val hint: Hint? = null,
    val tests: List<RuleTest>? = null,
    val wrongTries: Int? = null,
    val guesses: List<String>? = null,
    val clues: List<String>? = null,
    val tries: List<ShelfTry>? = null,
    val quiz: QuizProgress? = null,
    val explanation: Explanation? = null,
)

@Serializable(with = PuzzleViewSerializer::class)
sealed interface PuzzleView {
    val difficulty: Int
    val attempt: AttemptView

    data class SecretRule(
        override val difficulty: Int,
        val public: SecretRulePublic,
        override val attempt: AttemptView,
    ) : PuzzleView

    data class Glyph(
        override val difficulty: Int,
        val public: GlyphPublic,
        override val attempt: AttemptView,
    ) : PuzzleView

    data class Bridge(
        override val difficulty: Int,
        val public: BridgePublic,
        override val attempt: AttemptView,
    ) : PuzzleView

    data class FirstLine(
        override val difficulty: Int,
        val public: FirstLinePublic,
        override val attempt: AttemptView,
    ) : PuzzleView

    data class ShelfOrder(
        override val difficulty: Int,
        val public: ShelfPublic,
        override val attempt: AttemptView,
    ) : PuzzleView

    data class BooksQuiz(
        override val difficulty: Int,
        val public: BooksQuizPublic,
        override val attempt: AttemptView,
    ) : PuzzleView
}

@Serializable
data class DayView(val date: String, val puzzles: List<PuzzleView>)

sealed interface Verdict {
    data class RuleTested(val item: String, val fits: Boolean) : Verdict
    data class Correct(val correct: Boolean) : Verdict
    data class Link(val result: String) : Verdict
    data class Chain(val ok: Boolean, val links: Int?, val reason: String?, val at: Int?) : Verdict
    data class Shelf(val correct: Boolean, val positions: List<Boolean>) : Verdict
    data class QuizQuestion(val question: QuizCurrent) : Verdict
    data class QuizResult(val correct: Boolean, val timedOut: Boolean, val answer: Int, val fact: String) : Verdict
}

data class ActionResult(val attempt: AttemptView, val verdict: Verdict?)

object HintSerializer : KSerializer<Hint> {
    override val descriptor: SerialDescriptor = JsonObject.serializer().descriptor

    override fun deserialize(decoder: Decoder): Hint {
        val el = (decoder as JsonDecoder).decodeJsonElement()
        if (el is JsonPrimitive) return Hint.Text(el.content)
        val o = el as? JsonObject ?: throw SerializationException("hint is not text or an object")
        return when {
            "book" in o -> Hint.Lock(o.text("book"), o.number("position"))
            "glyph" in o -> Hint.GlyphHint(o.number("glyph"), o.text("meaning"))
            else -> throw SerializationException("unknown hint shape")
        }
    }

    private fun JsonObject.text(key: String): String =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?: throw SerializationException("hint: $key must be text")

    private fun JsonObject.number(key: String): Int =
        (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
            ?: throw SerializationException("hint: $key must be a whole number")

    override fun serialize(encoder: Encoder, value: Hint) = throw SerializationException("Hint is decode-only")
}

object PuzzleViewSerializer : KSerializer<PuzzleView> {
    override val descriptor: SerialDescriptor = JsonObject.serializer().descriptor

    override fun deserialize(decoder: Decoder): PuzzleView {
        val jd = decoder as JsonDecoder
        val o = jd.decodeJsonElement().jsonObject
        val json = jd.json
        val difficulty = o.getValue("difficulty").jsonPrimitive.int
        val attempt = json.decodeFromJsonElement(AttemptView.serializer(), o.getValue("attempt"))
        val pub = o.getValue("public")
        return when (val kind = o.getValue("kind").jsonPrimitive.content) {
            "secret_rule" -> PuzzleView.SecretRule(difficulty, json.decodeFromJsonElement(SecretRulePublic.serializer(), pub), attempt)
            "glyph" -> PuzzleView.Glyph(difficulty, json.decodeFromJsonElement(GlyphPublic.serializer(), pub), attempt)
            "bridge" -> PuzzleView.Bridge(difficulty, json.decodeFromJsonElement(BridgePublic.serializer(), pub), attempt)
            "first_line" -> PuzzleView.FirstLine(difficulty, json.decodeFromJsonElement(FirstLinePublic.serializer(), pub), attempt)
            "shelf_order" -> PuzzleView.ShelfOrder(difficulty, json.decodeFromJsonElement(ShelfPublic.serializer(), pub), attempt)
            "books_quiz" -> PuzzleView.BooksQuiz(difficulty, json.decodeFromJsonElement(BooksQuizPublic.serializer(), pub), attempt)
            else -> throw SerializationException("unknown puzzle kind: $kind")
        }
    }

    override fun serialize(encoder: Encoder, value: PuzzleView) = throw SerializationException("PuzzleView is decode-only")
}

object PlayJson {
    val json: Json = Json { ignoreUnknownKeys = true }

    private val knownKinds = Kind.entries.map { json.encodeToJsonElement(Kind.serializer(), it).jsonPrimitive.content }.toSet()

    /** Puzzles of a kind this app version does not know (a newer game) are left out, so the rest of the day still loads. */
    fun day(text: String): DayView {
        val o = json.parseToJsonElement(text) as? JsonObject ?: throw SerializationException("day is not an object")
        val puzzles = o["puzzles"] as? JsonArray ?: throw SerializationException("missing puzzles")
        val known = JsonArray(puzzles.filter { p -> ((p as? JsonObject)?.get("kind") as? JsonPrimitive)?.contentOrNull.let { it == null || it in knownKinds } })
        return json.decodeFromJsonElement(DayView.serializer(), JsonObject(o + ("puzzles" to known)))
    }

    /**
     * The reply carries no verdict tag, so the verdict shape follows the request [action].
     * Any malformed reply throws [SerializationException].
     */
    fun action(text: String, kind: Kind, action: String): ActionResult {
        val o = json.parseToJsonElement(text) as? JsonObject ?: throw SerializationException("reply is not an object")
        val attempt = json.decodeFromJsonElement(AttemptView.serializer(), o["attempt"] ?: throw SerializationException("missing attempt"))
        val v = o["verdict"] as? JsonObject ?: return ActionResult(attempt, null)
        val verdict: Verdict? = when (action) {
            "rule_test" -> Verdict.RuleTested(v.text("item"), v.bool("fits"))
            "rule_classify", "glyph_submit", "first_line_guess" -> Verdict.Correct(v.bool("correct"))
            "bridge_link" -> Verdict.Link(v.text("link"))
            "bridge_submit" -> Verdict.Chain(
                ok = v.bool("ok"),
                links = (v["links"] as? JsonPrimitive)?.intOrNull,
                reason = (v["reason"] as? JsonPrimitive)?.contentOrNull,
                at = (v["at"] as? JsonPrimitive)?.intOrNull,
            )
            "shelf_submit" -> Verdict.Shelf(
                correct = v.bool("correct"),
                positions = (v["positions"] as? JsonArray ?: throw SerializationException("missing positions"))
                    .map { (it as? JsonPrimitive)?.booleanOrNull ?: throw SerializationException("bad positions") },
            )
            "quiz_next" -> Verdict.QuizQuestion(
                json.decodeFromJsonElement(QuizCurrent.serializer(), v["question"] ?: throw SerializationException("missing question")),
            )
            "quiz_answer" -> Verdict.QuizResult(
                correct = v.bool("correct"),
                timedOut = v.bool("timedOut"),
                answer = (v["answer"] as? JsonPrimitive)?.intOrNull ?: throw SerializationException("missing answer"),
                fact = v.text("fact"),
            )
            else -> null
        }
        return ActionResult(attempt, verdict)
    }

    private fun JsonObject.text(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull ?: throw SerializationException("missing $key")

    private fun JsonObject.bool(key: String): Boolean =
        (this[key] as? JsonPrimitive)?.booleanOrNull ?: throw SerializationException("missing $key")
}
