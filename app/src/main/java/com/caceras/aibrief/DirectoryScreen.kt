package com.caceras.aibrief

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.Dp
import com.caceras.aibrief.data.Entity
import com.caceras.aibrief.data.EntityKind
import com.caceras.aibrief.data.NewsArticle
import com.caceras.aibrief.ui.components.EntryRow
import com.caceras.aibrief.ui.components.LogoMark
import com.caceras.aibrief.ui.components.IconMark
import com.caceras.aibrief.ui.components.Note
import com.caceras.aibrief.ui.components.PersonMark
import com.caceras.aibrief.ui.components.Picker
import com.caceras.aibrief.ui.components.SearchField
import com.caceras.aibrief.ui.components.TabHeader
import com.caceras.aibrief.ui.components.TabStrip
import com.caceras.aibrief.ui.components.TextAction
import com.caceras.aibrief.ui.components.column
import com.caceras.aibrief.ui.theme.Brief
import com.caceras.aibrief.ui.theme.Measure
import com.caceras.aibrief.ui.theme.Space
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The sections of the directory. Models have figures and an order of their own. */
internal enum class Section(val label: String, val kind: EntityKind?) {
    ALL("All", null), MODELS("Models", null), COMPANIES(EntityKind.COMPANY.label, EntityKind.COMPANY),
    TOOLS(EntityKind.TOOL.label, EntityKind.TOOL), PEOPLE(EntityKind.PERSON.label, EntityKind.PERSON),
    CONCEPTS(EntityKind.CONCEPT.label, EntityKind.CONCEPT),
    ORGANISATIONS(EntityKind.ORGANISATION.label, EntityKind.ORGANISATION),
}

private val SOURCE_DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US).withZone(ZoneOffset.UTC)

@Composable
internal fun DirectoryScreen(
    index: DirectoryIndex?,
    stories: List<NewsArticle>,
    list: LazyListState,
    panel: Dp,
    active: Boolean,
    openLink: (String) -> Unit,
    onOpen: (String) -> Unit,
) {
    val c = Brief.colors
    val keyboard = LocalSoftwareKeyboardController.current
    var section by rememberSaveable { mutableStateOf(Section.ALL) }
    var modality by rememberSaveable { mutableStateOf(Modality.TEXT) }
    var by by rememberSaveable { mutableStateOf(RankBy.SCORE) }
    var query by rememberSaveable { mutableStateOf("") }
    var explaining by remember { mutableStateOf(false) }
    val searching = query.isNotBlank()
    BackHandler(enabled = active && query.isNotEmpty()) { query = ""; keyboard?.hide(); list.requestScrollToItem(0) }

    Column(Modifier.fillMaxSize()) {
        TabHeader("Directory")
        TabStrip(Section.entries, section, { it.label }) { section = it; list.requestScrollToItem(0) }
        SearchField(query, "Search the directory") { query = it; list.requestScrollToItem(0) }
        if (index == null) { Note("Opening the directory…"); return@Column }
        val padding = PaddingValues(bottom = Space.xl + panel)
        if (searching) {
            val found by produceState<Pair<List<Entity>, List<ModelCard>>?>(null, index, query) {
                value = withContext(Dispatchers.Default) { index.search(query) }
            }
            // A search stays inside the chosen section; All looks everywhere.
            val entries = found?.first.orEmpty().filter { section == Section.ALL || it.kind == section.kind }
            val models = if (section == Section.ALL || section == Section.MODELS) found?.second.orEmpty() else emptyList()
            LazyColumn(state = list, contentPadding = padding, modifier = Modifier.weight(1f)) {
                if (entries.isNotEmpty() || models.isNotEmpty()) item("count") { Count(entries.size + models.size, "result") }
                items(entries, key = { it.id }) { EntityEntry(it, index, onOpen) }
                items(models.take(80), key = { it.id }) { ModelEntry(it, null, null, null, onOpen) }
                if (found != null && entries.isEmpty() && models.isEmpty()) item {
                    Note(if (section == Section.ALL) "Nothing by that name yet." else "Nothing by that name in ${section.label.lowercase()}.")
                }
            }
        } else if (section == Section.MODELS) {
            val orders = remember(index, modality) { index.ordersFor(modality) }
            val order = if (by in orders) by else orders.first()
            val ranked = remember(index, modality, order) { index.ranked(modality, order) }
            val best = remember(ranked, order) { ranked.firstOrNull()?.measure(order) ?: 0.0 }
            val numbered = order != RankBy.NEWEST && order != RankBy.NAME
            val places = remember(ranked, order) { sharedPlaces(ranked.map { it.shown(order) }) }
            LazyColumn(state = list, contentPadding = padding, modifier = Modifier.weight(1f)) {
                item("order") {
                    Row(Modifier.column().padding(start = Space.l, end = Space.s), verticalAlignment = Alignment.CenterVertically) {
                        Picker(Modality.entries, modality, { it.label }, "Kind of model: ${modality.label}") { modality = it }
                        Spacer(Modifier.width(Space.l))
                        Picker(orders, order, { it.label }, "Order: ${order.label}") { by = it }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { explaining = true }) {
                            Icon(Icons.Outlined.Info, "What this number means", tint = c.inkMuted)
                        }
                    }
                }
                itemsIndexed(ranked, key = { _, model -> model.id }) { position, model ->
                    ModelEntry(model, if (numbered) places[position] else null, model.shown(order),
                        // A longer bar should always be better, so prices and times have none.
                        if (numbered && order.higherIsBetter && best > 0) ((model.measure(order) ?: 0.0) / best).toFloat() else null, onOpen)
                }
                if (ranked.isEmpty()) item { Note("No figures for these models yet.") }
            }
            if (explaining) Explanation(index, modality, order, openLink) { explaining = false }
        } else {
            val entries = remember(index, section, stories) { index.entries(section.kind, stories) }
            LazyColumn(state = list, contentPadding = padding, modifier = Modifier.weight(1f)) {
                item("count") { Count(entries.size, "entry", "entries") }
                items(entries, key = { it.id }) { EntityEntry(it, index, onOpen) }
            }
        }
    }
}

/** Models that show the same figure share a place: 1, 2, 3, 4, 4, 6. */
internal fun sharedPlaces(shown: List<String?>): List<Int> {
    var place = 0
    return shown.mapIndexed { at, value -> if (at == 0 || value != shown[at - 1]) place = at + 1; place }
}

@Composable
private fun Count(count: Int, one: String, many: String = one + "s") {
    Text("$count ${if (count == 1) one else many}", style = Brief.type.meta, color = Brief.colors.inkMuted,
        modifier = Modifier.column().padding(horizontal = Space.l).padding(bottom = Space.xs))
}

/** The mark of an entry: a logo, a person's initials, or an icon for an idea. */
@Composable
internal fun EntityMark(entity: Entity, side: Dp = Measure.mark) = when {
    entity.kind == EntityKind.PERSON -> PersonMark(entity.name, side)
    entity.kind == EntityKind.CONCEPT && entity.logo == null -> IconMark(conceptIcon(entity.id), side)
    else -> LogoMark(entity.logo, entity.name, side)
}

@Composable
internal fun EntityEntry(entity: Entity, index: DirectoryIndex, onOpen: (String) -> Unit) {
    val company = remember(entity, index) { index.companyOf(entity) }
    val person = entity.kind == EntityKind.PERSON
    val small = if (person) entity.logo else company?.logo
    // "OpenAI · Assistant". A person's own line already names the company.
    val detail = if (company != null && entity.kind == EntityKind.TOOL) "${company.name} · ${entity.type}" else entity.type
    EntryRow(entity.name, detail, { onOpen(entity.id) }, mark = { EntityMark(entity) },
        detailMark = small?.takeIf { person || entity.kind == EntityKind.TOOL }?.let { { LogoMark(it, "", Measure.markSmall) } })
}

@Composable
internal fun ModelEntry(model: ModelCard, rank: Int?, value: String?, bar: Float?, onOpen: (String) -> Unit, detail: String = model.maker) {
    val maker = markFor("", model.maker)
    // In a ranking the bar says it all, so the maker's name steps aside.
    EntryRow(model.name, if (bar != null) "" else if (model.open) "$detail · Open weights" else detail, { onOpen(model.id) },
        mark = { LogoMark(model.mark, model.maker.ifBlank { model.name }) }, rank = rank, value = value, bar = bar,
        detailMark = maker?.takeIf { it != model.mark && detail == model.maker }?.let { { LogoMark(it, "", Measure.markSmall) } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Explanation(index: DirectoryIndex, modality: Modality, by: RankBy, openLink: (String) -> Unit, onClose: () -> Unit) {
    val c = Brief.colors
    val usage = by == RankBy.POPULAR
    ModalBottomSheet(onDismissRequest = onClose, containerColor = c.card) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Space.l)) {
            Text(by.label, style = Brief.type.headlineSmall, color = c.ink)
            Text(by.explain, style = Brief.type.deck, color = c.ink, modifier = Modifier.padding(top = Space.s))
            if (by == RankBy.COST) index.unit(modality)?.let {
                Text("Price ${it}.", style = Brief.type.deck, color = c.ink, modifier = Modifier.padding(top = Space.s))
            }
            if (by != RankBy.NAME) {
                val source = if (usage || by == RankBy.NEWEST) "OpenRouter" else "Artificial Analysis"
                val date = index.checkedAt(modality, by)?.let { ", " + SOURCE_DAY.format(it) }.orEmpty()
                TextAction("Source: $source$date") {
                    openLink(if (usage || by == RankBy.NEWEST) "https://openrouter.ai/rankings" else "https://artificialanalysis.ai/leaderboards/models")
                }
            }
            Spacer(Modifier.padding(bottom = Space.gutter))
        }
    }
}
