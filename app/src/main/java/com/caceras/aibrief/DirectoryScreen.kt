package com.caceras.aibrief

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import com.caceras.aibrief.data.Entity
import com.caceras.aibrief.data.EntityKind
import com.caceras.aibrief.data.NewsArticle
import com.caceras.aibrief.ui.components.EntryRow
import com.caceras.aibrief.ui.components.LogoMark
import com.caceras.aibrief.ui.components.Note
import com.caceras.aibrief.ui.components.Picker
import com.caceras.aibrief.ui.components.TabHeader
import com.caceras.aibrief.ui.components.TabStrip
import com.caceras.aibrief.ui.components.TextAction
import com.caceras.aibrief.ui.components.column
import com.caceras.aibrief.ui.theme.Brief
import com.caceras.aibrief.ui.theme.BriefShapes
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
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var explaining by remember { mutableStateOf(false) }
    fun closeSearch() { searching = false; query = ""; keyboard?.hide(); list.requestScrollToItem(0) }
    BackHandler(enabled = active && searching) { closeSearch() }

    Column(Modifier.fillMaxSize()) {
        if (searching) SearchBar(query, active, { query = it; list.requestScrollToItem(0) }, ::closeSearch)
        else {
            TabHeader("Directory") {
                IconButton(onClick = { searching = true }) { Icon(Icons.Outlined.Search, "Search the directory", tint = c.ink) }
            }
            TabStrip(Section.entries, section, { it.label }) { section = it; list.requestScrollToItem(0) }
        }
        if (index == null) { Note("Opening the directory…"); return@Column }
        val padding = PaddingValues(bottom = Space.xl + panel)
        if (searching) {
            val found by produceState(emptyList<Entity>() to emptyList<ModelCard>(), index, query) {
                value = withContext(Dispatchers.Default) { index.search(query) }
            }
            LazyColumn(state = list, contentPadding = padding, modifier = Modifier.weight(1f)) {
                items(found.first, key = { it.id }) { EntityEntry(it, onOpen) }
                items(found.second.take(80), key = { it.id }) { ModelEntry(it, null, null, null, onOpen) }
                if (query.isNotBlank() && found.first.isEmpty() && found.second.isEmpty()) item { Note("Nothing by that name yet.") }
            }
        } else if (section == Section.MODELS) {
            val orders = remember(index, modality) { index.ordersFor(modality) }
            val order = if (by in orders) by else orders.first()
            val ranked = remember(index, modality, order) { index.ranked(modality, order) }
            val best = remember(ranked, order) { ranked.firstOrNull()?.measure(order) ?: 0.0 }
            val numbered = order != RankBy.NEWEST && order != RankBy.NAME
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
                    ModelEntry(model, if (numbered) position + 1 else null, model.shown(order),
                        // A longer bar should always be better, so prices and times have none.
                        if (numbered && order.higherIsBetter && best > 0) ((model.measure(order) ?: 0.0) / best).toFloat() else null, onOpen)
                }
                if (ranked.isEmpty()) item { Note("No figures for these models yet.") }
            }
            if (explaining) Explanation(index, modality, order, openLink) { explaining = false }
        } else {
            val entries = remember(index, section, stories) { index.entries(section.kind, stories) }
            LazyColumn(state = list, contentPadding = padding, modifier = Modifier.weight(1f)) {
                items(entries, key = { it.id }) { EntityEntry(it, onOpen) }
            }
        }
    }
}

@Composable
internal fun EntityEntry(entity: Entity, onOpen: (String) -> Unit) = EntryRow(entity.name, entity.type, { onOpen(entity.id) },
    mark = { LogoMark(entity.logo, entity.name, round = entity.kind == EntityKind.PERSON) })

@Composable
internal fun ModelEntry(model: ModelCard, rank: Int?, value: String?, bar: Float?, onOpen: (String) -> Unit, detail: String = model.maker) =
    EntryRow(model.name, if (model.open) "$detail · Open weights" else detail, { onOpen(model.id) },
        mark = { LogoMark(model.mark, model.maker.ifBlank { model.name }) }, rank = rank, value = value, bar = bar)

@Composable
private fun SearchBar(query: String, active: Boolean, onChange: (String) -> Unit, onClose: () -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(active) { if (active && query.isEmpty()) focus.requestFocus() }
    Row(Modifier.column().heightIn(min = Space.touch + Space.gutter).padding(start = Space.l, end = Space.s),
        verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(query, onChange, singleLine = true, shape = BriefShapes.button, textStyle = Brief.type.deck,
            placeholder = { Text("Company, model, person, idea", style = Brief.type.deck) },
            modifier = Modifier.weight(1f).focusRequester(focus),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }))
        IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Close search", tint = Brief.colors.ink) }
    }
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
