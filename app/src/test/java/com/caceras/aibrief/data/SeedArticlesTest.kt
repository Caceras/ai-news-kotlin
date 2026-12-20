package com.caceras.aibrief.data

import java.time.Instant
import com.caceras.aibrief.ui.components.metaText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeedArticlesTest {
    @Test
    fun offlineEditionContainsDistinctReadableArticles() {
        val articles = SeedArticles.create(Instant.parse("2026-08-16T12:00:00Z"))

        assertTrue(articles.size >= 6)
        assertEquals(articles.size, articles.map { it.id }.distinct().size)
        assertTrue(articles.all { it.url.startsWith("https://") })
        assertTrue(articles.all { it.title.isNotBlank() && it.summary.isNotBlank() })
        assertTrue(articles.all { it.isOfflineBrief && it.source == "AI Brief" })
        assertTrue(articles.all { it.author == "AI Brief" && it.imageUrl == null })
    }

    @Test
    fun offlineEditionLinksAvoidRetiredDomains() {
        // aisi.gov stopped resolving when the institute moved under NIST; a
        // source button that opens a dead site is a broken feature for reviewers.
        val retired = listOf("aisi.gov")
        SeedArticles.create().forEach { article ->
            assertTrue(article.url, retired.none { article.url.contains(it) })
        }
    }

    @Test
    fun longBodiesRemainSearchableWithoutReadingEstimates() {
        val longBody = SeedArticles.create().first().copy(
            blocks = listOf(PostBlock.Paragraph((1..1000).joinToString(" ") { "word$it" })),
        )
        assertTrue(longBody.searchableText.contains("word1000"))
        assertTrue(!longBody.metaText().contains("min read"))
    }

    @Test
    fun cachedTextDoesNotAffectEqualityAndFollowsCopies() {
        val article = NewsArticle(
            id = "test-3",
            title = "Cached",
            source = "Test",
            url = "",
            publishedAt = Instant.parse("2026-11-01T00:00:00Z"),
            summary = "One two three.",
            category = NewsCategory.ALL,
        )
        val twin = article.copy()
        article.searchableText
        assertEquals(twin, article)
        assertEquals(twin.hashCode(), article.hashCode())

        val edited = article.copy(summary = "Rewritten summary")
        assertTrue(edited.searchableText.contains("Rewritten"))
        assertTrue(!edited.searchableText.contains("One two three"))
    }

    @Test
    fun allCategoriesHaveEnumLabels() {
        NewsCategory.entries.forEach { category ->
            assertTrue(category.label.isNotBlank())
        }
    }
}
