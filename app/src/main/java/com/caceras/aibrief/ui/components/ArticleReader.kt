package com.caceras.aibrief.ui.components

import android.text.format.DateFormat
import com.caceras.aibrief.data.Author
import com.caceras.aibrief.data.PostBlock
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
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
 * "March 4, 2026 · Updated Mar 5, 14:05", with the name first when the writer has no page. An
 * update stamp that is not later than publication says nothing and is left out.
 */
fun NewsArticle.bylineText(use24Hour: Boolean = true, zone: ZoneId = ZoneId.systemDefault(), named: Boolean = true): String = listOfNotNull(
    (author?.let { "By $it" } ?: source).takeIf { named },
    publishedAt.readerDate(zone),
    updatedAt?.takeIf { it.isAfter(publishedAt) }?.let { "Updated ${it.readerTime(use24Hour, zone)}" },
).joinToString(" · ")

/** The full story. Each format opens with its own header; the body is the same blocks everywhere. */
@Composable
fun ArticleReader(
    article: NewsArticle,
    radio: Radio,
    onOpenSource: () -> Unit,
    onBack: () -> Unit,
    /** Every part of this story's series, in order, when it belongs to one. */
    seriesParts: List<NewsArticle> = emptyList(),
    onOpenArticle: (NewsArticle) -> Unit = {},
    /** The story offered after this one, opened through [onOpenArticle]; hidden when null. */
    upNext: NewsArticle? = null,
    listState: LazyListState = rememberLazyListState(),
    /** The writer's own page data, when they have one. */
    writer: Author? = null,
    onOpenWriter: (String) -> Unit = {},
    /** Directory entries this story is about, drawn by the caller. */
    subjects: LazyListScope.() -> Unit = {},
    /** The first comments and the way in to the discussion, drawn by the caller. */
    discussion: LazyListScope.() -> Unit = {},
) {
    val c = Brief.colors
    val blocks = remember(article) { article.readerBlocks() }
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.card).wrapContentWidth().widthIn(max = Measure.page),
        state = listState,
        contentPadding = PaddingValues(bottom = if (radio.id == null) Space.section else 120.dp),
    ) {
        item("header") {
            Column(Modifier.readingMeasure()) {
                // Both controls scroll away with the headline. Only active audio floats.
                Row(Modifier.fillMaxWidth().padding(start = Space.xs, end = Space.l),
                    verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = c.ink)
                    }
                    val label = if (article.format == StoryFormat.OPINION) "Opinion" else article.sectionLabel()
                    StoryLabel(article.format, listOfNotNull(label, article.series?.label).joinToString(" · "),
                        modifier = Modifier.weight(1f).padding(end = Space.s))
                    ListenControl(article, radio)
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = Space.l)) {
                    Spacer(Modifier.height(Space.m))
                    Headline(article, Brief.type.display, maxLines = Int.MAX_VALUE)
                    Spacer(Modifier.height(Space.m))
                    if (writer == null) Text(article.bylineText(use24HourClock()), style = Brief.type.meta, color = c.inkMuted)
                    else Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "About ${writer.name}") { onOpenWriter(writer.id) }
                        .padding(vertical = Space.xs), verticalAlignment = Alignment.CenterVertically) {
                        PixelPortrait(writer.portrait)
                        Column(Modifier.padding(start = Space.m)) {
                            Text(writer.name, style = Brief.type.button, color = c.ink)
                            Text("AI writer · " + article.bylineText(use24HourClock(), named = false), style = Brief.type.meta, color = c.inkMuted)
                        }
                    }
                    if (article.format == StoryFormat.OPINION)
                        Text("The views in this column are the author’s own.", style = Brief.type.meta, color = c.inkMuted)
                    Spacer(Modifier.height(Space.gutter))
                    Collage(article, Modifier.clip(BriefShapes.button))
                    (article.imageCredit?.takeUnless { it == "Illustration by AI Brief" || it.startsWith("Illustration: AI Brief") }
                        ?: "AI-generated editorial illustration".takeIf { article.imageUrl == null })?.let {
                        Text(it, style = Brief.type.meta, color = c.inkMuted, modifier = Modifier.padding(top = Space.xs))
                    }
                }
            }
        }
        item("prose") {
            SelectionContainer {
                Column(Modifier.readingMeasure().padding(horizontal = Space.l)) {
                    if (article.summary.isNotBlank()) {
                        Spacer(Modifier.height(Space.l))
                        Text(article.summary, style = if (article.isOriginalPost) Brief.type.rowTitle else Brief.type.body,
                            color = c.ink)
                    }
                    blocks.forEach { block ->
                        Spacer(Modifier.height(if (block is PostBlock.Link) Space.s else Space.l))
                        PostBlockContent(block, opinion = false)
                    }
                }
            }
        }
        if (article.url.isNotBlank() && blocks.none { it is PostBlock.Link && it.url.trimEnd('/') == article.url.trimEnd('/') }) {
            item("original") {
                Text(if (article.isOfflineBrief) "Open context ↗" else "Read original source ↗",
                    style = Brief.type.button, color = c.ink,
                    modifier = Modifier.readingMeasure().padding(horizontal = Space.l)
                        .minimumInteractiveComponentSize().clickable(role = Role.Button, onClick = onOpenSource))
            }
        }
        if (article.series != null && seriesParts.size > 1) item("series") {
            SeriesContents(article, seriesParts, onOpenArticle)
        }
        subjects()
        discussion()
        if (upNext != null) item("upNext") {
            Column(Modifier.readingMeasure()) {
                PartHeading("Up next")
                RowCard(upNext, thumbnail = true, divider = false) { onOpenArticle(upNext) }
            }
        }
    }
}

/** Some older editions included the cover, opening paragraph or source twice. */
internal fun NewsArticle.readerBlocks(): List<PostBlock> {
    val links = mutableSetOf<String>()
    val paragraphs = mutableSetOf(summary.trim())
    return blocks.filter { block ->
        when (block) {
            is PostBlock.Image -> block.url != imageUrl
            is PostBlock.Link -> links.add(block.url.trimEnd('/'))
            is PostBlock.Paragraph -> paragraphs.add(block.text.trim())
            else -> true
        }
    }
}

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
