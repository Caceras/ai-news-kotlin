package com.caceras.aibrief

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.animation.core.tween
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import com.caceras.aibrief.data.*
import com.caceras.aibrief.ui.components.AsyncArticleImage
import com.caceras.aibrief.ui.components.Rule
import com.caceras.aibrief.ui.theme.*
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val modelDate = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US).withZone(ZoneOffset.UTC)

internal enum class Ordering(val label: String) {
    NEWEST("Newest"), SCORE("Intelligence"), ALPHA("Name A–Z"), COMPANY("Company"),
    SIZE("Largest context"), PRICE("Lowest input price");

    fun order(models: List<ModelListing>, scores: Map<String, Double>) = when (this) {
        NEWEST -> models.sortedByDescending { it.listed }
        SCORE -> models.sortedByDescending { scores[it.name] }
        ALPHA -> models.sortedBy { it.nameKey }
        COMPANY -> models.sortedWith(compareBy({ it.makerKey }, { it.nameKey }))
        SIZE -> models.sortedByDescending { it.context }
        PRICE -> models.sortedWith(compareBy<ModelListing> { it.inputPrice == null }
            .thenBy { it.priceKey })
    }
}

/** Built once on a worker for each edition, shared across tab visits. */
internal class ModelIndex(extras: EditionExtras) {
    val ranks = extras.rankings
    private val listings = catalogue(extras.directory?.listings.orEmpty())
    private val scores = ranks?.entries.orEmpty().associate { it.name to it.score }
    private val orders = Ordering.entries.associateWith { it.order(listings, scores) }
    private val marks = listings.associate { it.id to it.mark() }
    private val prices = listings.associate { it.id to it.inputPrice?.let { price -> "$$price/M" } }
    private val sizes = java.text.NumberFormat.getIntegerInstance(Locale.US).let { format ->
        listings.associate { it.id to it.context?.let { size -> format.format(size) } }
    }
    private val scoreLabels = scores.mapValues { "%.1f".format(Locale.US, it.value) }

    fun ordered(order: Ordering) = orders.getValue(order)
    fun mark(model: ModelListing) = marks[model.id]
    fun metric(model: ModelListing, order: Ordering) = when (order) {
        Ordering.SCORE -> scoreLabels[model.name]
        Ordering.SIZE -> sizes[model.id]
        Ordering.PRICE -> prices[model.id]
        else -> null
    }
}

@Composable
internal fun ModelsScreen(index: ModelIndex?, list: LazyListState, open: (String) -> Unit, panel: Dp, active: Boolean) {
    val c = Brief.colors
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val overlay = with(LocalDensity.current) { panel.roundToPx() }
    var order by rememberSaveable { mutableStateOf(Ordering.NEWEST) }
    var query by rememberSaveable { mutableStateOf("") }
    var search by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    fun resetList() {
        expanded = null
        list.requestScrollToItem(0)
    }
    fun closeSearch() {
        search = false
        query = ""
        keyboard?.hide()
        resetList()
    }
    BackHandler(enabled = active && search) { closeSearch() }
    val ranks = index?.ranks
    val ordered = index?.ordered(order).orEmpty()
    val results = if (query.isBlank()) ordered else {
        val filtered by produceState(ordered, ordered, query) {
            val text = query
            value = withContext(Dispatchers.Default) {
                val words = StorySearch.wordsOf(text)
                ordered.filter { it.matches(words, null) }
            }
        }
        filtered
    }
    Column(Modifier.fillMaxSize().wrapContentWidth().widthIn(max = Measure.text).fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = Space.l, end = Space.s, top = Space.s, bottom = Space.s),
            verticalAlignment = Alignment.CenterVertically) {
            if (search) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(active) { if (active && query.isEmpty()) focus.requestFocus() }
                OutlinedTextField(query, { query = it; resetList() }, singleLine = true,
                    modifier = Modifier.weight(1f).focusRequester(focus),
                    placeholder = { Text("Model, company or modality", style = Brief.type.deck) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }))
                IconButton(onClick = ::closeSearch) { Icon(Icons.Outlined.Close, "Close model search", tint = c.ink) }
            } else {
                Text("Models", style = Brief.type.wordmark, color = c.ink)
                Box(Modifier.weight(1f).padding(start = Space.s), contentAlignment = Alignment.CenterEnd) {
                    Row(Modifier.minimumInteractiveComponentSize().clickable(role = Role.Button,
                        onClickLabel = "Sort models") { menu = true }, verticalAlignment = Alignment.CenterVertically) {
                        Text(order.label, style = Brief.type.button, color = c.inkMuted,
                            modifier = Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(Icons.Outlined.ExpandMore, "Sort models", tint = c.inkMuted)
                    }
                    DropdownMenu(menu, { menu = false }, containerColor = c.card) {
                        Ordering.entries.forEach { choice ->
                            DropdownMenuItem(text = { Text(choice.label, color = c.ink) }, trailingIcon = {
                                if (choice == order) Icon(Icons.Outlined.Check, "Selected", tint = c.ink)
                            }, onClick = { order = choice; menu = false; resetList() })
                        }
                    }
                }
                IconButton(onClick = { search = true }) { Icon(Icons.Outlined.Search, "Search models", tint = c.ink) }
            }
        }
        LazyColumn(state = list, modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = Space.xl + panel)) {
            if (order == Ordering.SCORE && ranks != null) item("rank-label", contentType = "label") {
                Text("Artificial Analysis · Top 10" + ranks.checkedAt?.let { " · ${modelDate.format(it)} ↗" }.orEmpty(),
                    style = Brief.type.meta, color = c.inkMuted,
                    modifier = Modifier.clickable(role = Role.Button) { open(ranks.sourceUrl) }.padding(horizontal = Space.l, vertical = Space.m))
            }
            if (results.isEmpty()) item {
                Text(when {
                    index == null -> "Loading models…"
                    ordered.isEmpty() -> "Directory unavailable"
                    else -> "No matching models"
                }, style = Brief.type.deck, color = c.inkMuted, modifier = Modifier.padding(Space.l))
            }
            items(results, key = { it.id }, contentType = { "model" }) { model ->
                ModelRow(model, index?.mark(model), index?.metric(model, order), expanded == model.id,
                    onExpanded = {
                        // Only the tapped row may move the viewport. Never fight an active gesture.
                        scope.launch {
                            withFrameNanos { }
                            if (expanded != model.id || list.isScrollInProgress) return@launch
                            val layout = list.layoutInfo
                            val row = layout.visibleItemsInfo.firstOrNull { it.key == model.id } ?: return@launch
                            val shift = expansionScroll(row.offset, row.size, layout.viewportEndOffset - overlay)
                            if (shift > 0) list.animateScrollBy(shift.toFloat())
                        }
                    }) {
                    keyboard?.hide()
                    expanded = if (expanded == model.id) null else model.id
                }
            }
        }
    }
}

@Composable
private fun ModelRow(model: ModelListing, icon: String?, metric: String?, expanded: Boolean,
                     onExpanded: () -> Unit, toggle: () -> Unit) {
    val c = Brief.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.l)) {
        Column(Modifier.fillMaxWidth().animateContentSize(tween(Motion.pageMillis)) { before, after ->
                if (after.height > before.height) onExpanded()
            }
            .clickable(role = Role.Button, onClickLabel = if (expanded) "Hide details" else "Show details", onClick = toggle)
            .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }) {
            Row(Modifier.fillMaxWidth().padding(vertical = Space.gutter), verticalAlignment = Alignment.CenterVertically) {
                ModelMark(model, icon)
                Spacer(Modifier.width(Space.m))
                Column(Modifier.weight(1f)) {
                    Text(model.name, style = Brief.type.rowTitle, color = c.ink)
                    Text(if (expanded && model.openWeights) model.maker + " · Open weights" else model.maker,
                        style = Brief.type.meta, color = c.inkMuted)
                }
                if (metric != null) Text(metric, style = Brief.type.button, color = c.ink,
                    modifier = Modifier.padding(start = Space.s))
            }
            if (expanded) ModelDetails(model)
        }
        Rule()
    }
}

@Composable
private fun ModelDetails(model: ModelListing) {
    val roomy = LocalDensity.current.fontScale <= 1.3f
    Column(Modifier.fillMaxWidth().padding(start = if (roomy) Measure.modelMark + Space.m else Space.xxs,
        bottom = Space.gutter), verticalArrangement = Arrangement.spacedBy(Space.s)) {
        val fields = remember(model) {
            listOfNotNull(
                "Input" to model.inputs.modalities(),
                "Output" to model.outputs.modalities(),
                model.context?.let { "Context" to ("%,d".format(Locale.US, it) + " tokens") },
                model.rates()?.let { (if (it == "Free") "Price" else "Per 1M tokens") to it },
            ).filter { it.second.isNotBlank() }
        }
        fields.forEach { (label, value) ->
            if (roomy) {
                Row(Modifier.fillMaxWidth()) {
                    Text(label, style = Brief.type.meta, color = Brief.colors.inkMuted,
                        modifier = Modifier.weight(1f).alignByBaseline())
                    Text(value, style = Brief.type.deck, color = Brief.colors.ink,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(2f).alignByBaseline())
                }
            } else {
                Column {
                    Text(label, style = Brief.type.meta, color = Brief.colors.inkMuted)
                    Text(value, style = Brief.type.deck, color = Brief.colors.ink)
                }
            }
        }
    }
}

@Composable
private fun ModelMark(model: ModelListing, icon: String?) {
    val fallback = when (model.outputs.firstOrNull()) {
        "image", "segmentation" -> Icons.Outlined.Image
        "video" -> Icons.Outlined.Videocam
        "speech", "audio", "music", "transcription" -> Icons.Outlined.GraphicEq
        "embeddings", "rerank" -> Icons.Outlined.Hub
        "structure", "3D" -> Icons.Outlined.ViewInAr
        else -> Icons.Outlined.AutoAwesome
    }
    Box(Modifier.size(Measure.modelMark).clip(BriefShapes.button).background(Brief.colors.onImage)
        .padding(Space.xs), contentAlignment = Alignment.Center) {
        if (icon == null) Icon(fallback, null, tint = LightBrief.ink)
        else AsyncArticleImage(
            "https://raw.githubusercontent.com/Caceras/ai-news-kotlin/main/content/media/logos/$icon.${if (icon == "primeintellect") "jpg" else "png"}",
            null, Modifier.matchParentSize(), aspectRatio = null, fit = true,
            fixedSide = Measure.modelMark - Space.xs * 2, placeholderIcon = fallback)
    }
}
