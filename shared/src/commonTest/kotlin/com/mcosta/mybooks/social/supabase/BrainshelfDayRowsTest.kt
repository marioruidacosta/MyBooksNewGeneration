package com.mcosta.mybooks.social.supabase

import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.social.model.ActivityKind
import com.mcosta.mybooks.social.model.BrainshelfDayCard
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BrainshelfDayRowsTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun row(marks: String) = json.decodeFromString<FeedRow>(
        // As the server sends it: a day post has no book and no year.
        """{"id":8,"kind":"brainshelf_day","rating":null,"progress":null,"created_at":"2026-12-20T21:00:00Z",
        "actor_id":"a1","username":"ana","display_name":"Ana","avatar_path":null,
        "book_id":null,"isbn":null,"title":null,"authors":null,"cover_url":null,"review":null,"book_blurb":null,
        "book_pages":null,"book_current_page":null,"like_count":1,"liked_by_me":false,"review_year":null,
        "review_summary":{"date":"2026-12-20","number":9,"marks":$marks,"score":340,"streak":5}}""",
    )

    @Test
    fun aPostedDayHasItsCardAndNoBook() {
        val e = row("""["solved","failed","gave_up","solved","solved"]""").toEntry({ it })
        assertEquals(ActivityKind.BRAINSHELF_DAY, e.kind)
        assertNull(e.book)
        assertNull(e.yearReview)
        assertEquals(
            BrainshelfDayCard("2026-12-20", 9, listOf(Status.SOLVED, Status.FAILED, Status.GAVE_UP, Status.SOLVED, Status.SOLVED), 340, 5),
            e.brainshelfDay,
        )
    }

    @Test
    fun unknownMarkSkipsTheEntry() {
        assertNull(row("""["solved","lucky"]""").toEntry({ it }).brainshelfDay)
    }

    @Test
    fun aPlayingMarkIsNotAFinishedDay() {
        assertNull(row("""["solved","playing"]""").toEntry({ it }).brainshelfDay)
    }
}
