package com.caceras.aibrief

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.caceras.aibrief.data.EditionExtras
import com.caceras.aibrief.data.ModelListing
import com.caceras.aibrief.data.StorySearch
import com.caceras.aibrief.ui.components.RankingsModule
import com.caceras.aibrief.ui.components.Rule
import com.caceras.aibrief.ui.theme.Brief
import com.caceras.aibrief.ui.theme.BriefShapes
import com.caceras.aibrief.ui.theme.Measure
import com.caceras.aibrief.ui.theme.Space
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

private val modelDate = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US).withZone(ZoneOffset.UTC)

@Composable
internal fun ModelsScreen(extras: EditionExtras, list: LazyListState, open: (String) -> Unit,
                          refreshing: Boolean, onRefresh: () -> Unit) {
    val directory = extras.directory
    val models = directory?.listings.orEmpty()
    val c = Brief.colors
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    var section by rememberSaveable { mutableStateOf("All models") }
    var query by rememberSaveable { mutableStateOf("") }
    var output by rememberSaveable { mutableStateOf<String?>(null) }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    var filterMenu by remember { mutableStateOf(false) }
    fun resetList() {
        expanded = null
        scope.launch { list.scrollToItem(0) }
    }
    val modalities = remember(models) { models.flatMap { it.outputs }.distinct().sorted() }
    val results = remember(models, query, output, section) {
        val words = StorySearch.wordsOf(query)
        models.filter { (section != "Beyond OpenRouter" || it.reference != null) && it.matches(words, output) }
    }
    Column(Modifier.fillMaxSize().wrapContentWidth().widthIn(max = Measure.text).fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().selectableGroup().horizontalScroll(rememberScrollState()).padding(horizontal = Space.s)) {
            listOf("All models", "Benchmarks", "Beyond OpenRouter").forEach { name ->
                Text(name, style = Brief.type.button, color = if (section == name) c.ink else c.inkMuted,
                    modifier = Modifier.selectable(section == name, role = Role.Tab) {
                        section = name
                        query = ""
                        output = null
                        keyboard?.hide()
                        resetList()
                    }.padding(horizontal = Space.m, vertical = Space.gutter))
            }
        }
        Rule(Modifier.padding(horizontal = Space.l))
        if (section != "Benchmarks") {
            OutlinedTextField(query, { query = it; resetList() },
                placeholder = { Text("Model, company or input", style = Brief.type.deck) },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = ""; resetList() }) {
                    Icon(Icons.Outlined.Close, "Clear model search")
                } },
                singleLine = true, textStyle = Brief.type.deck, shape = BriefShapes.button,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                modifier = Modifier.fillMaxWidth().padding(start = Space.l, end = Space.l, top = Space.m))
            Row(Modifier.fillMaxWidth().padding(start = Space.l, end = Space.s), verticalAlignment = Alignment.CenterVertically) {
                Box {
                    Row(Modifier.minimumInteractiveComponentSize().clickable(role = Role.Button) { filterMenu = true },
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(output?.replaceFirstChar { it.uppercase() } ?: "All outputs", style = Brief.type.button, color = c.ink)
                        Icon(Icons.Outlined.ExpandMore, "Filter by output", tint = c.ink)
                    }
                    DropdownMenu(expanded = filterMenu, onDismissRequest = { filterMenu = false }) {
                        (listOf(null) + modalities).forEach { item ->
                            DropdownMenuItem(text = { Text(item?.replaceFirstChar { it.uppercase() } ?: "All outputs",
                                style = Brief.type.deck, color = c.ink) }, onClick = {
                                output = item; filterMenu = false; resetList()
                            })
                        }
                    }
                }
                Spacer(Modifier.width(Space.s))
                Text("${results.size} results", style = Brief.type.meta, color = c.inkMuted,
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
                IconButton(onClick = onRefresh, enabled = !refreshing) {
                    if (refreshing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Outlined.Refresh, "Refresh directory", tint = c.inkMuted)
                }
            }
        }
        LazyColumn(state = list, modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = Space.xl)) {
            if (section == "Benchmarks") {
                val ranks = extras.rankings
                if (ranks != null) item {
                    Text("Artificial Analysis · " + (ranks.checkedAt?.let(modelDate::format) ?: "Date unavailable"),
                        style = Brief.type.meta, color = c.inkMuted, modifier = Modifier.padding(start = Space.l, top = Space.l))
                    RankingsModule(ranks, ranks.entries.size, { open(ranks.sourceUrl) }, null)
                }
                item {
                    TextButton(onClick = { open("https://artificialanalysis.ai/leaderboards/models") },
                        modifier = Modifier.padding(horizontal = Space.m)) {
                        Text("Full evaluations and benchmarks ↗", style = Brief.type.button)
                    }
                }
            } else {
                item {
                    val credit = when {
                        directory == null -> "Directory unavailable. Refresh to try again."
                        section == "Beyond OpenRouter" -> "Selected by AI Brief · Source linked on each model"
                        else -> "${models.count { it.reference == null }} OpenRouter + ${models.count { it.reference != null }} selected · ${modelDate.format(directory.checked)}"
                    }
                    Text(credit, style = Brief.type.meta, color = c.inkMuted,
                        modifier = Modifier.padding(start = Space.l, end = Space.l, bottom = Space.s))
                }
                if (results.isEmpty() && directory != null) item {
                    Text("No matching models", style = Brief.type.rowTitle, color = c.ink, modifier = Modifier.padding(Space.l))
                    TextButton(onClick = { query = ""; output = null; resetList() }, modifier = Modifier.padding(horizontal = Space.m)) {
                        Text("Clear filters", style = Brief.type.button)
                    }
                }
                items(results, key = { it.id }) { model ->
                    ModelRow(model, expanded == model.id, open) {
                        keyboard?.hide()
                        expanded = if (expanded == model.id) null else model.id
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelRow(model: ModelListing, expanded: Boolean, open: (String) -> Unit, toggle: () -> Unit) {
    val c = Brief.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.l)) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = toggle)
            .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
            .padding(vertical = Space.m), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(model.name, style = Brief.type.rowTitle, color = c.ink)
                Text(model.maker + "  ·  " + model.outputs.joinToString(", "), style = Brief.type.meta, color = c.inkMuted)
            }
            Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = c.inkMuted)
        }
        if (expanded) {
            val info = listOfNotNull(
                if (model.reference == null) model.id else "AI Brief selection",
                "Input · " + model.inputs.joinToString(", "),
                "Output · " + model.outputs.joinToString(", "),
                model.listed?.let { "Listed on OpenRouter · ${modelDate.format(it)}" },
                model.context?.let { "Context · ${"%,d".format(Locale.US, it)} tokens" },
                "Open weights".takeIf { model.openWeights },
                model.inputPrice?.let { "Input · $$it / million text tokens" },
                model.outputPrice?.let { "Output · $$it / million text tokens" },
            )
            info.forEach { Text(it, style = Brief.type.deck, color = c.inkMuted, modifier = Modifier.padding(bottom = Space.xs)) }
            Text(if (model.reference == null) "View on OpenRouter ↗" else "Original source ↗",
                style = Brief.type.button, color = c.ink, modifier = Modifier.minimumInteractiveComponentSize()
                    .clickable(role = Role.Button) { open(model.source) })
        }
        Rule()
    }
}
