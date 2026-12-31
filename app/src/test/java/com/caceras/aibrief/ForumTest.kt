package com.caceras.aibrief

import com.caceras.aibrief.data.ForumJson
import com.caceras.aibrief.data.ago
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForumTest {
    private val thread = """{"id":"t1","title":"Hej","subject":null,"subjectTitle":null,"last":1000,"name":"Ada","author":"m1","replies":2"""

    @Test fun readsAListAndSkipsBrokenRows() {
        val rows = ForumJson.threads("""{"threads":[$thread},{"id":"t2"}]}""")
        assertEquals(listOf("t1"), rows.map { it.id })
        assertNull(rows.single().subject)
        assertEquals(2, rows.single().replies)
    }

    @Test fun readsADiscussionAndKnowsYourOwnPosts() {
        val post = """{"id":"p1","author":"m1","name":"Ada","body":"Hello","created":5,"mine":true}"""
        val talk = ForumJson.talk("""{"thread":$thread,"posts":[$post]}}""")!!
        assertTrue(talk.posts.single().mine)
    }

    @Test fun aStoryWithoutCommentsHasNoDiscussion() = assertNull(ForumJson.talk("""{"thread":null}"""))

    @Test fun timeIsShort() {
        val now = Instant.parse("2026-12-31T12:00:00Z")
        fun said(seconds: Long) = ago(now.minusSeconds(seconds), now) { "date" }
        assertEquals(listOf("now", "5 min", "3 h", "2 d", "date"), listOf(20L, 300L, 10_900L, 180_000L, 2_000_000L).map(::said))
    }
}
