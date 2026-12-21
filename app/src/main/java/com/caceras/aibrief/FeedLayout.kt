package com.caceras.aibrief

import com.caceras.aibrief.data.NewsArticle
import com.caceras.aibrief.data.StoryFormat
import java.time.Instant

/** One feature and one uninterrupted chronological list. */
data class FeedLayout(val lead: NewsArticle?, val latest: List<NewsArticle>) {
    fun hasThumbnail(index: Int): Boolean = index in latest.indices && index < 4

    companion object {
        fun compose(articles: List<NewsArticle>, now: Instant): FeedLayout {
            val newest = articles.sortedByDescending { it.publishedAt }.distinctBy { it.id }
            val lead = newest.firstOrNull { it.isBreakingAt(now) }
                ?: newest.firstOrNull { it.format in leadFormats }
                ?: newest.firstOrNull { it.format != StoryFormat.SPONSORED && it.format != StoryFormat.RUMOUR }
            return FeedLayout(lead, newest.filterNot { it.id == lead?.id })
        }
        private val leadFormats = setOf(StoryFormat.NEWS, StoryFormat.EXPLAINER, StoryFormat.RELEASE,
            StoryFormat.COMPANY, StoryFormat.BENCHMARK, StoryFormat.EVALUATION)
    }
}

/** The next edition can change both the lead and the heights of the first rows. */
internal fun feedForViewport(
    displayed: List<NewsArticle>,
    incoming: List<NewsArticle>,
    browsing: Boolean,
    searchShown: Boolean,
): List<NewsArticle> =
    if (browsing && !searchShown && displayed.isNotEmpty()) displayed else incoming
