package com.caceras.aibrief

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.caceras.aibrief.data.Author
import com.caceras.aibrief.data.EntityKind
import com.caceras.aibrief.data.ForumThread
import com.caceras.aibrief.data.NewsArticle
import com.caceras.aibrief.ui.components.FactRow
import com.caceras.aibrief.ui.components.LogoMark
import com.caceras.aibrief.ui.components.Note
import com.caceras.aibrief.ui.components.PageBar
import com.caceras.aibrief.ui.components.PartHeading
import com.caceras.aibrief.ui.components.PixelPortrait
import com.caceras.aibrief.ui.components.RowCard
import com.caceras.aibrief.ui.components.TextAction
import com.caceras.aibrief.ui.components.column
import com.caceras.aibrief.ui.theme.Brief
import com.caceras.aibrief.ui.theme.Measure
import com.caceras.aibrief.ui.theme.Space
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val FULL_DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.US).withZone(ZoneOffset.UTC)
private const val STORIES_SHOWN = 12

/** Everything a page can lead to, so pages never know about the navigation behind them. */
internal class Doors(
    val back: () -> Unit,
    val entry: (String) -> Unit,
    val story: (NewsArticle) -> Unit,
    val writer: (String) -> Unit,
    val talk: (String) -> Unit,
    val compose: (String?) -> Unit,
    val link: (String) -> Unit,
)

/** The home of a company, a person, an idea or a model. */
@Composable
internal fun EntryPage(
    id: String,
    index: DirectoryIndex?,
    stories: List<NewsArticle>,
    talks: Loaded<List<ForumThread>>?,
    visible: (List<ForumThread>) -> List<ForumThread>,
    onLoadTalks: () -> Unit,
    doors: Doors,
) {
    LaunchedEffect(id) { onLoadTalks() }
    val entity = index?.entity(id)
    val model = index?.model(id)
    val about = remember(id, stories, index) {
        // A company's page also gathers the stories about its models.
        val own = if (entity?.kind == EntityKind.COMPANY) index.modelsBy(entity).mapTo(hashSetOf()) { it.id } else emptySet()
        stories.filter { story -> story.entities.any { it == id || it in own } }
    }
    LazyColumn(Modifier.fillMaxSize().background(Brief.colors.paper), rememberLazyListState(), PaddingValues(bottom = Space.section)) {
        item("bar") { PageBar(doors.back, Modifier.column()) }
        when {
            index == null -> item { Note("Opening…") }
            entity != null -> {
                item("head") { Heading(entity.name, entity.type, entity.about) {
                    LogoMark(entity.logo, entity.name, Measure.markLarge, round = entity.kind == EntityKind.PERSON) } }
                items(entity.facts) { (label, value) -> FactRow(label, value) }
                if (entity.kind == EntityKind.COMPANY) {
                    val made = index.modelsBy(entity)
                    if (made.isNotEmpty()) {
                        item("models") { PartHeading("Models") }
                        items(made.take(6), key = { it.id }) { made ->
                            // The company is the page, so the row says when the model came out instead.
                            ModelEntry(made, null, made.shown(RankBy.SCORE), null, doors.entry,
                                detail = made.shown(RankBy.NEWEST) ?: made.modality.label)
                        }
                    }
                }
                val related = index.related(id)
                if (related.isNotEmpty()) {
                    item("related") { PartHeading("Related") }
                    items(related.take(8), key = { "related-" + it.id }) { EntityEntry(it, doors.entry) }
                }
            }
            model != null -> modelPage(model, index, doors)
            else -> item { Note("This page is no longer in the directory.") }
        }
        if (about.isNotEmpty()) {
            item("stories") { PartHeading("Stories") }
            items(about.take(STORIES_SHOWN), key = { it.id }) { story ->
                Column(Modifier.column()) { RowCard(story, thumbnail = true) { doors.story(story) } }
            }
        }
        if (entity != null || model != null) {
            item("talks") { PartHeading("Discussions") }
            val threads = visible(talks?.value.orEmpty())
            items(threads, key = { "talk-" + it.id }) { ThreadRow(it, showSubject = false) { doors.talk(it.id) } }
            item("start") {
                TextAction("Start a discussion", Modifier.column().padding(horizontal = Space.l)) { doors.compose(id) }
            }
        }
    }
}

@Composable
private fun Heading(name: String, type: String, about: String, mark: @Composable () -> Unit) {
    val c = Brief.colors
    Column(Modifier.column().padding(horizontal = Space.l).padding(top = Space.s, bottom = Space.gutter)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            mark()
            Spacer(Modifier.width(Space.gutter))
            Column(Modifier.weight(1f)) {
                Text(name, style = Brief.type.headline, color = c.ink, modifier = Modifier.semantics { heading() })
                Spacer(Modifier.height(Space.xs))
                Text(type, style = Brief.type.deck, color = c.inkMuted)
            }
        }
        if (about.isNotBlank()) {
            Spacer(Modifier.height(Space.l))
            Text(about, style = Brief.type.body, color = c.ink)
        }
    }
}

private fun LazyListScope.modelPage(model: ModelCard, index: DirectoryIndex, doors: Doors) {
    val listing = model.listing
    val row = model.row
    val kind = when (model.modality) {
        Modality.TEXT -> "Language model"
        Modality.IMAGE -> "Image model"
        Modality.VIDEO -> "Video model"
        Modality.VOICE -> "Voice and sound model"
        Modality.OTHER -> "Specialised model"
    }
    item("head") {
        Heading(model.name, kind + if (model.open) " · Open weights" else "", model.review?.verdict.orEmpty()) {
            LogoMark(model.mark, model.maker.ifBlank { model.name }, Measure.markLarge)
        }
    }
    val text = model.modality == Modality.TEXT
    val unit = index.unit(model.modality)
    val place = RankBy.SCORE.let { by -> index.ranked(model.modality, by).indexOf(model).takeIf { it >= 0 && row?.score != null } }
    items(listOfNotNull(
        model.review?.best?.takeIf { it.isNotBlank() }?.let { "Best for" to it },
        model.review?.weak?.takeIf { it.isNotBlank() }?.let { "Keep in mind" to it },
        row?.rating?.let { "Our score" to "%.1f of 10".format(Locale.US, it) },
        row?.score?.let { (if (text) "Intelligence Index" else "Blind test score") to
            "%.0f".format(Locale.US, it) + place?.let { at -> " (number ${at + 1})" }.orEmpty() },
        row?.cost?.let { (if (text) "Cost per task" else "Price") to ModelCard.money(it) + if (text) "" else unit?.let { " $it" }.orEmpty() },
        row?.minutes?.let { "Time per task" to "%.0f minutes".format(Locale.US, it) },
        row?.speed?.let { "Writing speed" to "%.0f tokens per second".format(Locale.US, it) },
        model.tokens?.let { "Use on OpenRouter" to "%.1f trillion tokens a week".format(Locale.US, it / 1e12) },
        listing?.rates()?.let { (if (it == "Free") "Price" else "Per million tokens") to it },
        (listing?.context ?: row?.context)?.let { "Context window" to "%,d tokens".format(Locale.US, it) },
        listing?.inputs?.modalities()?.takeIf { it.isNotBlank() }?.let { "Takes" to it },
        listing?.outputs?.modalities()?.takeIf { it.isNotBlank() }?.let { "Makes" to it },
        model.released?.let { "Released" to FULL_DAY.format(it) },
    )) { (label, value) -> FactRow(label, value) }
    if (row != null) item("source") {
        Note("Measured by Artificial Analysis" + (if (text) " at the model's strongest setting. Our score is calculated from " +
            "these figures and is not a hands-on test." else " in blind tests."))
    }
    index.makerOf(model)?.let { maker ->
        item("maker") { PartHeading("Made by") }
        item("company") { EntityEntry(maker, doors.entry) }
        val siblings = index.modelsBy(maker).filter { it.id != model.id }.take(4)
        if (siblings.isNotEmpty()) {
            item("siblings") { PartHeading("Also from ${maker.name}") }
            items(siblings, key = { it.id }) { other ->
                ModelEntry(other, null, other.shown(RankBy.SCORE), null, doors.entry,
                    detail = other.shown(RankBy.NEWEST) ?: other.modality.label)
            }
        }
    }
}

/** One of our writers: who they are, that they are an AI, and what they have written. */
@Composable
internal fun WriterPage(author: Author?, stories: List<NewsArticle>, doors: Doors) {
    LazyColumn(Modifier.fillMaxSize().background(Brief.colors.paper), rememberLazyListState(), PaddingValues(bottom = Space.section)) {
        item("bar") { PageBar(doors.back, Modifier.column()) }
        if (author == null) item { Note("This writer has left.") } else {
            item("head") { Heading(author.name, "AI writer · ${author.beat}", author.about) { PixelPortrait(author.portrait, Measure.markLarge) } }
            item("honest") {
                Note("${author.name} is not a person. The stories are researched and written by an AI, Claude, from the sources listed " +
                    "under each one. If something is wrong, tell us from the menu on the first page.")
            }
            val written = stories.filter { it.authorId == author.id }
            if (written.isNotEmpty()) item("stories") { PartHeading("Stories") }
            items(written, key = { it.id }) { story ->
                Column(Modifier.column()) { RowCard(story, thumbnail = true) { doors.story(story) } }
            }
        }
    }
}
