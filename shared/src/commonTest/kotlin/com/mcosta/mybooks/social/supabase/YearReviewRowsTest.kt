package com.mcosta.mybooks.social.supabase

import com.mcosta.mybooks.social.model.ActivityKind
import com.mcosta.mybooks.social.model.CommunityNews
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class YearReviewRowsTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val person = """"actor_id":"a1","username":"ana","display_name":"Ana","avatar_path":null"""

    @Test
    fun aPublishedYearInReviewHasItsCardAndNoBook() {
        val row = json.decodeFromString<FeedRow>(
            // As the server sends it: a review has no book, so the book's fields are all null (authors too).
            """{"id":7,"kind":"year_review","rating":null,"progress":null,"created_at":"2026-12-28T10:00:00Z",$person,
            "book_id":null,"isbn":null,"title":null,"authors":null,"cover_url":null,"review":null,"book_blurb":null,
            "book_pages":null,"book_current_page":null,"like_count":2,"liked_by_me":true,"review_year":2026,"review_summary":{"v":1,"year":2026,"books":42,"pages":12300,
            "average":4.1,"goal":null,"favourites":[],"longest":null,"shortest":null,"busiestMonth":null,"topAuthor":null,
            "first":"Ulysses","latest":null,"mosaic":[]}}""",
        )
        val e = row.toEntry({ it })
        assertEquals(ActivityKind.YEAR_REVIEW, e.kind)
        assertNull(e.book)
        assertEquals(42 to 12300, e.yearReview?.let { it.books to it.pages })
        assertEquals(2, e.likeCount)
    }

    @Test
    fun aPublishedCardsSharedPhotosComeFromThisServer() {
        val row = json.decodeFromString<FeedRow>(
            """{"id":9,"kind":"year_review","created_at":"2026-12-28T10:00:00Z",$person,"book_id":null,"title":null,
            "review_year":2026,"review_summary":{"v":1,"year":2026,"books":1,"pages":0,"average":null,"goal":null,
            "favourites":[{"title":"Stoner","cover":"shared-covers/a1/s1.jpg","rating":5,"pages":null,"bookId":null}],
            "longest":null,"shortest":null,"busiestMonth":null,"topAuthor":null,"first":"Stoner","latest":null,
            "mosaic":[{"title":"Stoner","cover":"shared-covers/a1/s1.jpg","rating":5,"pages":null,"bookId":null}]}}""",
        )
        val e = row.toEntry({ it }) { coverLink(it, "https://x.supabase.co") }
        val link = "https://x.supabase.co/storage/v1/object/public/shared-covers/a1/s1.jpg"
        assertEquals(link, e.yearReview?.favourites?.single()?.cover)
        assertEquals(link, e.yearReview?.mosaic?.single()?.cover)
    }

    @Test
    fun aBookEntryIsAsBefore() {
        val row = json.decodeFromString<FeedRow>(
            """{"id":8,"kind":"finished","created_at":"2026-12-28T10:00:00Z",$person,"book_id":"b1","title":"Os Maias",
            "authors":"Eça de Queirós","review_year":null,"review_summary":null}""",
        )
        val e = row.toEntry({ it })
        assertEquals("Os Maias", e.book?.title)
        assertNull(e.yearReview)
    }

    @Test
    fun communityNewsTellsLikesAndAcceptedRequests() {
        val rows = json.decodeFromString<List<CommunityNewsRow>>(
            """[{"kind":"like","person_id":"p1","username":"rui","display_name":"Rui","avatar_path":null,"activity_id":7,
            "activity_kind":"finished","title":"Os Maias","review_year":null,"at":"2026-12-28T10:00:00Z"},
            {"kind":"accepted","person_id":"p2","username":"ana","display_name":"Ana","avatar_path":null,"activity_id":null,
            "activity_kind":null,"title":null,"review_year":null,"at":"2026-12-27T09:00:00Z"}]""",
        )
        val news = rows.mapNotNull { it.toNews { p -> p } }
        assertEquals(listOf(CommunityNews.Kind.LIKE, CommunityNews.Kind.ACCEPTED), news.map { it.kind })
        assertEquals(ActivityKind.FINISHED, news[0].activityKind)
        assertEquals("Os Maias", news[0].title)
        assertEquals("Ana", news[1].person.displayName)
    }
}
