package com.caceras.aibrief.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import com.caceras.aibrief.ui.theme.Measure
import com.caceras.aibrief.R
import com.caceras.aibrief.data.NewsArticle
import com.caceras.aibrief.data.NewsCategory
import com.caceras.aibrief.data.StoryFormat
import com.caceras.aibrief.ui.theme.Brief
import com.caceras.aibrief.ui.theme.BriefShapes
import com.caceras.aibrief.ui.theme.Space
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil

/** Original illustrations used when a story has no picture of its own. Never photographs of real events. */
@DrawableRes
fun categoryArtwork(category: NewsCategory): Int = when (category) {
    NewsCategory.RESEARCH -> R.drawable.editorial_research
    NewsCategory.BUILDERS -> R.drawable.editorial_builders
    NewsCategory.POLICY -> R.drawable.editorial_policy
    else -> R.drawable.editorial_studio
}

/** Photo ratios. Every picture in the app uses one of these. */
object Ratio {
    const val HERO = 16f / 10f
    /** The lead is taller than a headline photo, so the page opens on a picture. */
    const val LEAD = 4f / 3f
    const val PAIR = 4f / 3f
    const val THUMB = 16f / 10f
    const val VIDEO = 16f / 9f
}

/** A story's cover, or its topic illustration when it has none or the download fails. */
@Composable
fun ArticleArtwork(
    article: NewsArticle,
    modifier: Modifier = Modifier,
    ratio: Float? = Ratio.HERO,
    url: String? = article.imageUrl,
) {
    val fallback = categoryArtwork(article.category)
    if (!url.isNullOrBlank()) {
        AsyncArticleImage(url, null, modifier, ratio, fallbackResource = fallback)
    } else {
        AsyncArticleImage(bundledArt(fallback), null, modifier, ratio)
    }
}

/**
 * Breaking news cover: one picture, two side by side, or one large beside two
 * stacked. Pictures are separated by a thin paper-coloured seam.
 */
@Composable
fun Collage(article: NewsArticle, modifier: Modifier = Modifier, ratio: Float? = Ratio.HERO) {
    val pictures = article.pictures
    Box(modifier.then(if (ratio != null) Modifier.fillMaxWidth().aspectRatio(ratio) else Modifier)
        .background(Brief.colors.paper)) {
        when (pictures.size) {
            0, 1 -> ArticleArtwork(article, Modifier.fillMaxSize(), ratio = null)
            2 -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                pictures.forEach { ArticleArtwork(article, Modifier.weight(1f).fillMaxHeight(), null, it) }
            }
            else -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                ArticleArtwork(article, Modifier.weight(1.4f).fillMaxHeight(), null, pictures[0])
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    ArticleArtwork(article, Modifier.weight(1f).fillMaxWidth(), null, pictures[1])
                    ArticleArtwork(article, Modifier.weight(1f).fillMaxWidth(), null, pictures[2])
                }
            }
        }
    }
}

/** The red lead-in a headline carries, when the post has one. Breaking news says so with its flag and tag instead. */
fun NewsArticle.kickerText(): String? = kicker

/** The headline with its kicker set in red before it, as one line of type. */
@Composable
fun kickerHeadline(article: NewsArticle): AnnotatedString {
    val red = Brief.colors.breakingInk
    return remember(article.title, article.kickerText(), red) {
        buildAnnotatedString {
            article.kickerText()?.let { kicker ->
                withStyle(SpanStyle(color = red)) { append(kicker.uppercase(Locale.US)); append(": ") }
            }
            append(article.title)
        }
    }
}

/**
 * Stories this reader has opened. Provided around the front page and Explore,
 * not the reader, so headlines there turn muted once read.
 */
val LocalReadStories = compositionLocalOf<Set<String>> { emptySet() }

@Composable
fun Headline(article: NewsArticle, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = 4,
             color: Color? = null) {
    val read = article.id in LocalReadStories.current
    MarkedText(kickerHeadline(article), article.mark, style, color ?: if (read) Brief.colors.inkMuted else Brief.colors.ink,
        modifier.semantics {
            heading()
            if (read) stateDescription = "Read"
        }, scaledLines(maxLines))
}

/** Words with the logo of each company or tool they name set right before the name. */
@Composable
internal fun MarkedText(words: AnnotatedString, fallback: String?, style: TextStyle, color: Color, modifier: Modifier = Modifier,
                        maxLines: Int = Int.MAX_VALUE) {
    val marks = remember(words, fallback) { headlineMarks(words.text, fallback) }
    val marked = remember(words, marks) {
        buildAnnotatedString {
            var from = 0
            marks.forEach { (at, logo) ->
                append(words.subSequence(from, at))
                appendInlineContent(logo, " ")
                append(NO_BREAK)
                from = at
            }
            append(words.subSequence(from, words.length))
        }
    }
    val content = remember(marks, style) {
        // Each logo is as tall as the capitals beside it and never parts from its name at a line end.
        marks.associate { (_, logo) ->
            logo to InlineTextContent(Placeholder(1.em, 1.em, PlaceholderVerticalAlign.TextCenter)) {
                LogoMark(logo, "", with(LocalDensity.current) { style.fontSize.toDp() })
            }
        }
    }
    Text(marked, style = style, inlineContent = content, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

private const val NO_BREAK = "\u00A0"

/**
 * How many lines a capped headline or deck may use at the reader's font scale.
 * Caps are drawn for default text; at 200 % system text a four-line headline
 * needs about eight, so the cap grows with the scale and the card grows with it
 * instead of cutting the words off.
 */
fun linesForScale(lines: Int, fontScale: Float): Int =
    if (lines == Int.MAX_VALUE || fontScale <= 1f) lines else ceil(lines * fontScale).toInt()

@Composable
@ReadOnlyComposable
fun scaledLines(lines: Int): Int = linesForScale(lines, LocalDensity.current.fontScale)

/** The one-line follow-up under a headline. The arrow is decoration and is not read aloud. */
@Composable
fun Deck(text: String, modifier: Modifier = Modifier, maxLines: Int = 2, color: Color = Brief.colors.ink) {
    if (text.isBlank()) return
    Row(modifier) {
        Text("➤", style = Brief.type.deck, color = color, modifier = Modifier.clearAndSetSemantics { })
        Spacer(Modifier.width(Space.s))
        Text(text, style = Brief.type.deck, color = color, maxLines = scaledLines(maxLines), overflow = TextOverflow.Ellipsis)
    }
}

/** The small caps label above a story: its format and topic, or its sponsor. */
fun NewsArticle.tagText(): String = when (format) {
    StoryFormat.SPONSORED -> "Sponsored · ${sponsor.orEmpty()}"
    StoryFormat.NEWS -> category.takeIf { it != NewsCategory.ALL }?.label ?: "News"
    StoryFormat.REVIEW -> listOfNotNull(format.label, rating?.let(::stars)).joinToString(" · ")
    else -> listOfNotNull(format.label, category.takeIf { it != NewsCategory.ALL }?.label).joinToString(" · ")
}.uppercase(Locale.US)

/**
 * The label above a story in the reader. A breaking story's red band already
 * says "Breaking", so its label names only the topic (or nothing) instead of
 * saying it twice, on screen and in TalkBack.
 */
fun NewsArticle.readerTagText(): String? =
    if (format == StoryFormat.BREAKING) category.takeIf { it != NewsCategory.ALL }?.label?.uppercase(Locale.US)
    else tagText()

@Composable
fun Tag(article: NewsArticle, modifier: Modifier = Modifier, color: Color = Brief.colors.accent,
        text: String = article.tagText()) {
    // A sponsored label wraps rather than hide who paid; other labels stay on one line.
    Text(text, style = Brief.type.tag, color = color,
        maxLines = if (article.format == StoryFormat.SPONSORED) Int.MAX_VALUE else 1,
        overflow = TextOverflow.Ellipsis, modifier = modifier)
}

/** "★★★★☆" for four out of five. */
fun stars(rating: Int): String = "★".repeat(rating.coerceIn(0, 5)) + "☆".repeat(5 - rating.coerceIn(0, 5))

private val CARD_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.US)
private val CARD_DATE_WITH_YEAR: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)

/**
 * "4 Oct" this year, "4 Oct 2025" otherwise, so a story from last year never
 * passes for this week's on the front page.
 */
internal fun cardDate(publishedAt: Instant, zone: ZoneId, today: LocalDate): String {
    val day = publishedAt.atZone(zone).toLocalDate()
    return (if (day.year == today.year) CARD_DATE else CARD_DATE_WITH_YEAR).format(day)
}

/** "4 Oct" */
fun NewsArticle.metaText(zone: ZoneId = ZoneId.systemDefault(), today: LocalDate = LocalDate.now(zone)): String {
    val date = cardDate(publishedAt, zone, today)
    return listOfNotNull(
        source.takeUnless { isOriginalPost },
        date,
        "Background reading".takeIf { isOfflineBrief },
    ).joinToString(" · ")
}

@Composable
fun Meta(article: NewsArticle, modifier: Modifier = Modifier, color: Color = Brief.colors.inkMuted) {
    Text(article.metaText(), style = Brief.type.meta, color = color, modifier = modifier)
}

private fun Modifier.story(onClick: () -> Unit) =
    semantics(mergeDescendants = true) {}.clickable(role = Role.Button, onClickLabel = READ_STORY, onClick = onClick)

/** What TalkBack says a story tap does: "Double tap to read story". */
const val READ_STORY = "Read story"

internal fun NewsArticle.sectionLabel(): String = when (format) {
    StoryFormat.SPONSORED -> "Sponsored by $sponsor"
    StoryFormat.OPINION -> "Opinion · ${author ?: source}"
    StoryFormat.REVIEW -> "Review" + (rating?.let { " · ${stars(it)}" } ?: "")
    else -> format.label
}

@Composable
fun LeadStory(article: NewsArticle, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().story(onClick).padding(horizontal = Space.l)) {
        ArticleArtwork(article, Modifier.clip(BriefShapes.button))
        Spacer(Modifier.height(Space.gutter))
        Headline(article, Brief.type.display, maxLines = Int.MAX_VALUE)
        Spacer(Modifier.height(Space.s))
        Text(article.sectionLabel() + " · " + article.metaText(), style = Brief.type.meta, color = Brief.colors.inkMuted)
    }
}

@Composable
fun RowCard(article: NewsArticle, onClick: () -> Unit) = RowCard(article, false, coverSwipe = true, onClick = onClick)

@Composable
fun RowCard(article: NewsArticle, thumbnail: Boolean, coverSwipe: Boolean = false, divider: Boolean = true, onClick: () -> Unit) {
    val c = Brief.colors
    // Cover the swipe-to-remove layer until the reader actually swipes.
    Column(Modifier.fillMaxWidth().then(if (coverSwipe) Modifier.background(c.card) else Modifier).story(onClick).padding(horizontal = Space.l)) {
        Row(Modifier.fillMaxWidth().padding(vertical = Space.m), verticalAlignment = Alignment.CenterVertically) {
            if (thumbnail) {
                ArticleArtwork(article, Modifier.width(Measure.thumb).clip(BriefShapes.button), ratio = Ratio.THUMB)
                Spacer(Modifier.width(Space.m))
            }
            Column(Modifier.weight(1f)) {
                Headline(article, Brief.type.rowTitle, maxLines = Int.MAX_VALUE)
                Spacer(Modifier.height(Space.xs))
                Text(article.sectionLabel() + " · " + article.metaText(), style = Brief.type.meta, color = c.inkMuted)
            }
        }
        if (divider) Rule()
    }
}

@Composable
fun Rule(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(Space.hairline).background(Brief.colors.rule))
}

@Composable
fun SectionRibbon(title: String, modifier: Modifier = Modifier) {
    Text(title, style = Brief.type.bodyHeading, color = Brief.colors.ink,
        modifier = modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.gutter)
            .semantics { heading() })
}
