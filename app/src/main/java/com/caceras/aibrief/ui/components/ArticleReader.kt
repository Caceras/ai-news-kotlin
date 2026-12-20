package com.caceras.aibrief.ui.components

import androidx.compose.runtime.getValue
import android.text.format.DateFormat
import com.caceras.aibrief.data.PostBlock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import com.caceras.aibrief.ReaderTextSize
import com.caceras.aibrief.readingProgress
import com.caceras.aibrief.data.NewsArticle
import com.caceras.aibrief.data.StoryFormat
import com.caceras.aibrief.ui.theme.Brief
import com.caceras.aibrief.ui.theme.BriefShapes
import com.caceras.aibrief.ui.theme.Measure
import com.caceras.aibrief.ui.theme.Space
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Every date in the reader reads the same way: "March 4, 2026". */
private val READER_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.US)
private val READER_TIME_24: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.US)
private val READER_TIME_12: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.US)

// The zone is resolved per call, so dates stay right if the device changes time zone.
private fun Instant.readerDate(zone: ZoneId) = READER_DATE.withZone(zone).format(this)

/** "Mar 5, 14:05", or "Mar 5, 2:05 PM" on a phone set to the 12-hour clock. */
internal fun Instant.readerTime(use24Hour: Boolean, zone: ZoneId = ZoneId.systemDefault()): String =
    (if (use24Hour) READER_TIME_24 else READER_TIME_12).withZone(zone).format(this)

/** Whether times should read like the phone's clock (Settings › Date & time › Use 24-hour format). */
@Composable
@ReadOnlyComposable
private fun use24HourClock(): Boolean = DateFormat.is24HourFormat(LocalContext.current)

/**
 * "By Name · March 4, 2026 · Updated Mar 5, 14:05". An update
 * stamp that is not later than publication says nothing and is left out.
 */
fun NewsArticle.bylineText(use24Hour: Boolean = true, zone: ZoneId = ZoneId.systemDefault()): String = listOfNotNull(
    author?.let { if (it == "AI Brief · Automated") "Automated brief" else "By $it" } ?: source,
    publishedAt.readerDate(zone),
    updatedAt?.takeIf { it.isAfter(publishedAt) }?.let { "Updated ${it.readerTime(use24Hour, zone)}" },
).joinToString(" · ")

/** The full story. Each format opens with its own header; the body is the same blocks everywhere. */
@Composable
fun ArticleReader(
    article: NewsArticle,
    isSaved: Boolean,
    radio: Radio,
    onToggleSaved: () -> Unit,
    onShare: () -> Unit,
    onOpenSource: () -> Unit,
    onBack: () -> Unit,
    /** Every part of this story's series, in order, when it belongs to one. */
    seriesParts: List<NewsArticle> = emptyList(),
    onOpenArticle: (NewsArticle) -> Unit = {},
    /** The story offered after this one, opened through [onOpenArticle]; hidden when null. */
    upNext: NewsArticle? = null,
    /** Opens a correction email about this story; the link is hidden when null. */
    onReportError: (() -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
    /** How large the headline and story text are set, on top of the system font size. */
    textSize: ReaderTextSize = ReaderTextSize.STANDARD,
    /** Moves to the next text size; the Aa button is hidden when null. */
    onCycleTextSize: (() -> Unit)? = null,
) {
    val c = Brief.colors
    val haptic = LocalHapticFeedback.current
    val blocks = remember(article) { article.blocks.filterNot { it is PostBlock.Image && it.url == article.imageUrl } }
    Column(Modifier.fillMaxSize().background(c.card).wrapContentWidth().widthIn(max = Measure.page)) {
        Row(Modifier.fillMaxWidth().background(c.card).padding(horizontal = Space.xs),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back to stories", tint = c.ink)
            }
            Spacer(Modifier.weight(1f))
            if (onCycleTextSize != null) IconButton(onClick = onCycleTextSize) {
                Icon(Icons.Outlined.FormatSize, "Text size: ${textSize.label}. Change text size",
                    tint = c.ink)
            }
            IconButton(onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggleSaved()
            }) {
                Icon(if (isSaved) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                    if (isSaved) "Remove from saved" else "Save article", tint = c.ink)
            }
            IconButton(onClick = onShare) { Icon(Icons.Outlined.Share, "Share article", tint = c.ink) }
        }
        ReadingProgressBar(listState)
        LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(bottom = if (radio.id == null) Space.section else 120.dp)) {
            item("header") {
                Column(Modifier.readingMeasure().padding(horizontal = Space.l, vertical = Space.m)) {
                    ScaledText(textSize) {
                        Text(listOfNotNull(if (article.format == StoryFormat.OPINION) "Opinion" else article.sectionLabel(), article.series?.label).joinToString(" · "),
                            style = Brief.type.meta,
                            color = if (article.format == StoryFormat.BREAKING) c.breakingInk else c.inkMuted)
                        Spacer(Modifier.height(Space.s))
                        Headline(article, Brief.type.display, maxLines = Int.MAX_VALUE)
                        Spacer(Modifier.height(Space.s))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(article.bylineText(use24HourClock()), style = Brief.type.meta, color = c.inkMuted,
                                modifier = Modifier.weight(1f).padding(end = Space.s))
                            ListenControl(article, radio)
                        }
                        if (article.format == StoryFormat.OPINION)
                            Text("The views in this column are the author’s own.", style = Brief.type.meta, color = c.inkMuted)
                    }
                    Spacer(Modifier.height(Space.m))
                    Collage(article)
                    (article.imageCredit?.takeUnless { it == "Illustration by AI Brief" } ?: "AI-generated editorial illustration".takeIf { article.imageUrl == null })?.let {
                        Text(it, style = Brief.type.meta, color = c.inkMuted, modifier = Modifier.padding(top = Space.xs))
                    }
                    if (article.isOriginalPost && article.summary.isNotBlank()) {
                        Spacer(Modifier.height(Space.l))
                        ScaledText(textSize) { Text(article.summary, style = Brief.type.rowTitle, color = c.ink) }
                    }
                }
            }
            item("prose") {
                ScaledText(textSize) { SelectionContainer {
                    Column(Modifier.readingMeasure().padding(horizontal = Space.l)) {
                        if (article.isOriginalPost) blocks.forEachIndexed { index, block ->
                            if (index > 0) Spacer(Modifier.height(Space.l))
                            PostBlockContent(block, opinion = false)
                        } else Text(article.summary, style = Brief.type.body, color = c.ink)
                    }
                } }
            }
            if (article.series != null && seriesParts.size > 1) item("series") {
                SeriesContents(article, seriesParts, onOpenArticle)
            }
            if (upNext != null) item("upNext") {
                Column(Modifier.padding(top = Space.xxl)) {
                    Text("UP NEXT", style = Brief.type.tag, color = c.accent,
                        modifier = Modifier.padding(horizontal = Space.gutter).semantics { heading() })
                    RowCard(upNext) { onOpenArticle(upNext) }
                }
            }
            item("footer") {
                Column(Modifier.readingMeasure().padding(start = Space.l, end = Space.l, top = Space.xxl)) {
                    Rule()
                    Spacer(Modifier.height(Space.l))
                    if (article.url.isNotBlank()) {
                        Row(Modifier.minimumInteractiveComponentSize().border(Space.hairline, c.ink, BriefShapes.button)
                            .clickable(role = Role.Button, onClickLabel = "Open in browser", onClick = onOpenSource)
                            .padding(horizontal = Space.gutter, vertical = Space.m),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(if (article.isOfflineBrief) "Open context" else "Read original source",
                                style = Brief.type.button, color = c.ink)
                            Spacer(Modifier.width(Space.s))
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(16.dp), tint = c.ink)
                        }
                        Spacer(Modifier.height(Space.m))
                    }
                    Text(when {
                        article.format == StoryFormat.SPONSORED -> "Paid content from ${article.sponsor}, published by AI Brief."
                        article.isOriginalPost -> "Published by AI Brief · Caceras"
                        else -> "Reporting and research from ${article.source}."
                    }, style = Brief.type.meta, color = c.inkMuted)
                    if (onReportError != null) {
                        Text("Spotted an error? Report it", style = Brief.type.button, color = c.ink,
                            modifier = Modifier.minimumInteractiveComponentSize()
                                .clickable(role = Role.Button, onClickLabel = "Email a correction",
                                    onClick = onReportError))
                    }
                    Spacer(Modifier.height(Space.l))
                    Text("Back to stories  ←", style = Brief.type.button, color = c.accent,
                        modifier = Modifier.minimumInteractiveComponentSize().spokenAs("Back to stories")
                            .clickable(role = Role.Button, onClick = onBack))
                }
            }
        }
    }
}

/**
 * Sets text inside [content] [size] times larger than the system font size.
 * Only text grows: spacing and pictures keep their size, and cards around the
 * text grow with it (see the large-text rule in CLAUDE.md).
 */
@Composable
private fun ScaledText(size: ReaderTextSize, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    if (size == ReaderTextSize.STANDARD) content()
    else CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale * size.scale),
        content = content)
}

/**
 * A thin bar under the masthead that fills as the reader moves through the
 * story's text. It is drawn, not recomposed, on every scroll frame, and
 * TalkBack skips it: the reader's position is already announced by the list.
 */
@Composable
private fun ReadingProgressBar(listState: LazyListState) {
    val c = Brief.colors
    val progress by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val prose = info.visibleItemsInfo.firstOrNull { it.key == "prose" }
            when {
                prose != null -> readingProgress(prose.offset, prose.size, info.viewportSize.height)
                listState.firstVisibleItemIndex > PROSE_INDEX -> 1f
                else -> 0f
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(Space.xxs).background(c.rule).clearAndSetSemantics {}
        .drawBehind {
            val filled = size.width * progress
            val left = if (layoutDirection == LayoutDirection.Rtl) size.width - filled else 0f
            drawRect(c.ink, topLeft = Offset(left, 0f), size = Size(filled, size.height))
        })
}

/** Position of the "prose" item in the reader's list, after the header. */
private const val PROSE_INDEX = 1

/**
 * Centres a column of reading text and stops it at [Measure.text]. On a
 * tablet or a phone held sideways, lines of body type would otherwise run past
 * a hundred characters, which is hard to read; pictures keep the full width.
 */
private fun Modifier.readingMeasure(): Modifier =
    fillMaxWidth().wrapContentWidth().widthIn(max = Measure.text).fillMaxWidth()

/** "In this series": every part, this one marked, the others one tap away. */
@Composable
private fun SeriesContents(article: NewsArticle, parts: List<NewsArticle>, onOpen: (NewsArticle) -> Unit) {
    val c = Brief.colors
    val series = article.series ?: return
    Column(Modifier.padding(start = Space.l, end = Space.l, top = Space.xxl).fillMaxWidth()
        .background(c.masthead, BriefShapes.card).padding(Space.gutter)) {
        Text("IN THIS SERIES", style = Brief.type.tag, color = c.opinionAccent)
        Spacer(Modifier.height(Space.xs))
        Text(series.title, style = Brief.type.headlineSmall, color = c.onMasthead,
            modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(Space.s))
        parts.forEach { part ->
            val current = part.id == article.id
            Row(Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                .then(if (current) Modifier else Modifier.clickable(role = Role.Button, onClickLabel = READ_STORY) { onOpen(part) })
                .padding(vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
                Text("${part.series?.part}", style = Brief.type.headline,
                    color = if (current) c.opinionAccent else c.onMasthead.copy(alpha = 0.6f),
                    modifier = Modifier.width(Space.xxl))
                Text(part.title + if (current) "  (reading now)" else "", style = Brief.type.rowTitle,
                    color = c.onMasthead)
            }
        }
    }
}
