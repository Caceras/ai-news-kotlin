package com.caceras.aibrief

import com.caceras.aibrief.data.NewsArticle
import com.caceras.aibrief.data.NewsCategory
import com.caceras.aibrief.data.SeriesInfo
import com.caceras.aibrief.data.StoryFormat
import com.caceras.aibrief.data.EditionExtras
import com.caceras.aibrief.data.PostBlock
import com.caceras.aibrief.data.recordingUrl
import com.caceras.aibrief.data.StoredArticles
import com.caceras.aibrief.ui.components.readerBlocks
import com.caceras.aibrief.ui.components.symbol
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

    @Test fun backgroundRefreshKeepsVisibleRowsUntilTheReaderReturnsToTheTop() {
        val old = listOf(story("old", 2), story("row", 3))
        val fresh = listOf(story("new", 1)) + old
        assertEquals(old, feedForViewport(old, fresh, browsing = true, searchShown = false))
        assertEquals(fresh, feedForViewport(old, fresh, browsing = false, searchShown = false))
        assertEquals(fresh, feedForViewport(old, fresh, browsing = true, searchShown = true))
        assertEquals(fresh, feedForViewport(emptyList(), fresh, browsing = true, searchShown = false))
    }

    @Test fun exactlyFourThumbnailsAfterTheLead() {
        val layout = FeedLayout.compose((0..7).map { story(it.toString(), it.toLong()) }, now)
        assertEquals("0", layout.lead?.id)
        assertEquals(listOf("1", "2", "3", "4"),
            layout.latest.filterIndexed { index, _ -> layout.hasThumbnail(index) }.map { it.id })
        assertFalse(layout.hasThumbnail(-1))
        assertFalse(FeedLayout.compose(listOf(story("only", 0)), now).hasThumbnail(0))
    }

    @Test fun readerDoesNotRepeatItsCoverSummaryParagraphsOrSource() {
        val body = PostBlock.Paragraph("Detail")
        val link = PostBlock.Link("Source", "https://example.org/post")
        val more = PostBlock.Link("Other", "https://example.org/other")
        val article = story("story", 0).copy(summary = "Opening", imageUrl = "cover",
            blocks = listOf(PostBlock.Image("cover"), PostBlock.Paragraph(" Opening "),
                body, body, link, link.copy(url = link.url + "/"), more))
        assertEquals(listOf(body, link, more), article.readerBlocks())
    }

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

    @Test fun narrationSurvivesSavingAndIsRestrictedToThePublisher() {
        val url = "https://github.com/Caceras/ai-news-kotlin/releases/download/audio-2026-12/${"a".repeat(32)}.mp3"
        assertEquals(url, recordingUrl(url))
        assertEquals(null, recordingUrl(url.replace("github.com", "other.test")))
        val story = story("sample", 1).copy(audioUrl = url)
        assertEquals(url,StoredArticles.decode(StoredArticles.encode(listOf(story), 1)).single().audioUrl)
    }

    @Test fun modelIndexKeepsEveryOrderingAndReusesRowsBetweenVisits() {
        val extras = EditionExtras.parse(java.io.File("../content/posts.json").readText())
        val index = ModelIndex(extras)
        val rows = catalogue(requireNotNull(extras.directory).listings)
        val scores = extras.rankings?.entries.orEmpty().associate { it.name to it.score }
        for (sort in Ordering.entries) {
            assertEquals(sort.order(rows, scores), index.ordered(sort))
            assertTrue(index.ordered(sort) === index.ordered(sort))
        }
        assertTrue(rows.all { it.mark() == index.mark(it) })
        assertTrue(rows.all { index.metric(it, Ordering.NEWEST) == null })
        val withPrice = rows.first { it.inputPrice != null }
        assertEquals("$${withPrice.inputPrice}/M", index.metric(withPrice, Ordering.PRICE))
        val empty = ModelIndex(EditionExtras.EMPTY)
        assertTrue(Ordering.entries.all { empty.ordered(it).isEmpty() })
    }

    @Test fun expansionScrollOnlyRevealsClippedDetails() {
        assertEquals(0, expansionScroll(150, 300, 620))
        assertEquals(130, expansionScroll(450, 300, 620))
        assertEquals(200, expansionScroll(200, 800, 620))
        assertEquals(0, expansionScroll(-25, 800, 620))
    }

    @Test fun storyFormatsHaveDistinctIcons() {
        assertEquals(StoryFormat.entries.size, StoryFormat.entries.map { it.symbol().name }.distinct().size)
    }

    @Test fun aliasesCollapseWithoutLosingFreeOnlyModelsOrSeparateVersions() {
        val template = EditionExtras.parse(java.io.File("../content/posts.json").readText()).directory!!.listings.first()
        fun model(id: String, name: String) = template.copy(id = id, name = name, maker = "Maker")
        val rows = listOf(model("m/a:batch", "Alpha (batch)"), model("m/a:free", "Alpha (free)"),
            model("m/a:tee", "Alpha (TEE)"), model("~m/a-latest", "Alpha Latest"), model("m/a", "Alpha"),
            model("m/anon", "Alpha"), model("m/a2", "Alpha 2"), model("m/b:free", "Beta (free)"),
            model("m/c-latest", "Charlie Latest"), model("openrouter/auto", "Auto Router"),
            model("m/mini", "Alpha Mini"), model("m/dated", "Alpha (2026-03-04)"))
        val expected = setOf("Alpha", "Alpha 2", "Beta", "Alpha Mini", "Alpha (2026-03-04)")
        assertEquals(expected, catalogue(rows).map { it.name }.toSet())
        assertEquals("m/a", catalogue(rows).first().id)
        assertEquals(expected.size, catalogue(rows.reversed()).size)
    }

    @Test fun directoryCanSortAndDisplayMakerMarks() {
        val raw = java.io.File("../content/posts.json").readText()
        val extras = EditionExtras.parse(raw)
        val directory = requireNotNull(extras.directory)
        val expected = org.json.JSONObject(raw).getJSONObject("extras").getJSONObject("directory").getInt("count")
        assertEquals(expected, directory.listings.count { it.reference == null })
        assertTrue(directory.listings.any { it.reference != null })
        assertTrue(directory.listings.any { it.matches(listOf("google"), "video") })
        assertTrue(directory.listings.flatMap { it.outputs }.containsAll(listOf("speech", "embeddings", "image")))
        val models = directory.listings
        val scores = mapOf(models.last().name to 50.0)
        assertEquals(models.last().name, Ordering.SCORE.order(models,scores).first().name)
        val visible = catalogue(models)
        assertTrue(visible.size < models.size)
        assertEquals(visible.size, visible.distinctBy { it.makerKey to it.nameKey }.size)
        assertTrue(visible.none { it.name.endsWith("Latest") || it.name.endsWith("(batch)") })
        val files = java.io.File("../content/media/logos").listFiles()!!.map { it.nameWithoutExtension }.toSet()
        val missing = visible.filter { it.mark() !in files }.map { it.maker }.distinct()
        assertTrue("Missing bundled logos for $missing", missing.isEmpty())
        assertEquals(models.mapNotNull { it.context }.maxOrNull(), Ordering.SIZE.order(models,scores).first().context)
        assertEquals(models.mapNotNull { it.inputPrice?.toBigDecimal() }.minOrNull(),
            Ordering.PRICE.order(models,scores).first().inputPrice?.toBigDecimal())
        Ordering.entries.forEach { assertEquals(models.size, it.order(models,scores).size) }
    }
}
