package com.caceras.aibrief

import com.caceras.aibrief.data.NewsArticle
import com.caceras.aibrief.data.NewsCategory
import com.caceras.aibrief.data.SeriesInfo
import com.caceras.aibrief.data.StoryFormat
import com.caceras.aibrief.data.EditionExtras
import com.caceras.aibrief.data.PostBlock
import com.caceras.aibrief.ui.components.narration
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedLayoutTest {
    private val now = Instant.parse("2026-11-05T12:00:00Z")

    private fun story(id: String, hoursAgo: Long, format: StoryFormat = StoryFormat.NEWS) = NewsArticle(
        id = id, title = id, source = "AI Brief", url = "", publishedAt = now.minus(Duration.ofHours(hoursAgo)),
        summary = "", category = NewsCategory.ALL, format = format, sponsor = "Acme".takeIf {
            format == StoryFormat.SPONSORED })

    @Test fun emptyEdition() {
        assertEquals(FeedLayout(null, emptyList()), FeedLayout.compose(emptyList(), now))
    }

    @Test fun breakingExpiresAndRevisionsCount() {
        val stale = story("breaking", 30, StoryFormat.BREAKING)
        val newer = story("news", 1)
        assertEquals(newer, FeedLayout.compose(listOf(newer, stale), now).lead)
        val revised = stale.copy(updatedAt = now.minusSeconds(30))
        assertEquals(revised, FeedLayout.compose(listOf(newer, revised), now).lead)
    }

    @Test fun chronologicalWithoutDuplicateLeadOrSeriesParts() {
        val input = StoryFormat.entries.mapIndexed { i, format -> story(format.name, i.toLong(), format) }
        val part = story("part", 0).copy(series = SeriesInfo("art", "Art", 1, 2))
        val layout = FeedLayout.compose(input.reversed() + part + part, now)
        assertEquals(StoryFormat.BREAKING, layout.lead?.format)
        assertEquals(input.size, layout.latest.size)
        assertEquals(input.size, layout.latest.map { it.id }.distinct().size)
        assertFalse(layout.lead in layout.latest)
        assertEquals(layout.latest.sortedByDescending { it.publishedAt }, layout.latest)
    }

    @Test fun sponsoredAndUnconfirmedStoriesCannotLead() {
        val latest = listOf(story("ad", 1, StoryFormat.SPONSORED), story("tip", 2, StoryFormat.RUMOUR))
        assertEquals(FeedLayout(null, latest), FeedLayout.compose(latest, now))
        val news = story("story", 4)
        assertEquals(news, FeedLayout.compose(latest + story("op", 3, StoryFormat.OPINION) + news, now).lead)
    }

    @Test fun narrationIsCompleteWithoutRawLinks() {
        val article = story("sample", 1).copy(blocks = listOf(
            PostBlock.Paragraph("First. Second."),
            PostBlock.Quote("The quote", "Author"),
            PostBlock.Bullets(listOf("One", "Two")),
            PostBlock.Link("Source", "https://example.org"),
            PostBlock.Paragraph("x".repeat(9000))))
        val parts = narration(article)
        assertTrue(parts.all { it.length <= 2800 })
        assertTrue(parts.containsAll(listOf("First.", "Second.", "The quote", "Author", "One", "Two")))
        assertEquals(9000, parts.joinToString("").count { it == 'x' })
        assertFalse(parts.any { it.contains("https") })
    }

    @Test fun directoryAndRoundupSurvivePublication() {
        val raw = java.io.File("../content/posts.json").readText()
        val extras = EditionExtras.parse(raw)
        val directory = requireNotNull(extras.directory)
        val expected = org.json.JSONObject(raw).getJSONObject("extras").getJSONObject("directory").getInt("count")
        assertEquals(expected, directory.listings.count { it.reference == null })
        assertTrue(directory.listings.any { it.reference != null })
        assertTrue(directory.listings.any { it.matches(listOf("google"), "video") })
        assertTrue(directory.listings.flatMap { it.outputs }.containsAll(listOf("speech", "embeddings", "image")))
        val brief = requireNotNull(directory.briefing())
        assertTrue(brief.blocks.any { it is PostBlock.Link })
        assertTrue(brief.author!!.contains("Automated"))
        assertTrue(narration(brief).contains(brief.title))
    }
}
