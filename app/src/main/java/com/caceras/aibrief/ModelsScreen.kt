package com.caceras.aibrief

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
import androidx.compose.ui.unit.dp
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

private val knownMarks = """
    primeintellect scaledown deepgram openai google anthropic meta kimi gemini deepmind claude deepseek qwen mistral zai
    nvidia perplexity recraft cohere minimax bfl aws microsoft bytedance elevenlabs fishaudio liquid
    voyage tencent alibaba openrouter aionlabs typesafeai cloudflare morph upstage baseten stepfun
    assemblyai xiaomimimo krea sakana xai baai baidu perceptron runway reka relace langchain grok
    huggingface ideogram stability luma adobe github apple flux sora
""".trim().split(Regex("""\s+""")).toSet()
private val brandAlias = mapOf("moonshotai" to "kimi", "moonshot" to "kimi", "blackforestlabs" to "bfl",
    "amazon" to "aws", "microsoftai" to "microsoft", "bytedanceseed" to "bytedance",
    "liquidai" to "liquid", "voyageaibymongodb" to "voyage", "xiaomi" to "xiaomimimo",
    "rekaai" to "reka", "typesafe" to "typesafeai", "googledeepmind" to "deepmind", "metaai" to "meta")

private val familyMarks = setOf("gemini", "claude", "kimi", "grok", "qwen", "sora")

internal fun ModelListing.mark(): String? {
    val brand = makerKey.filter { it.isLetterOrDigit() }
    val family = nameKey.substringBefore(" ")
    return family.takeIf { it in familyMarks }
        ?: brandAlias[brand] ?: brand.takeIf { it in knownMarks }
}

/** Built once on a worker for each edition, shared across tab visits. */
internal class ModelIndex(extras: EditionExtras) {
    val ranks = extras.rankings
    private val listings = extras.directory?.listings.orEmpty()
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
                ModelRow(model, index?.mark(model), index?.metric(model, order), expanded == model.id, open) {
                    keyboard?.hide()
                    expanded = if (expanded == model.id) null else model.id
                }
            }
        }
    }
}

@Composable
private fun ModelRow(model: ModelListing, icon: String?, metric: String?, expanded: Boolean, open: (String) -> Unit, toggle: () -> Unit) {
    val c = Brief.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.l)
        .animateContentSize(tween(Motion.pageMillis))) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = toggle)
            .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
            .padding(vertical = Space.gutter), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(Measure.modelMark).clip(BriefShapes.button).background(if (icon != null) c.onImage else c.rule)
                .padding(Space.xs), contentAlignment = Alignment.Center) {
                if (icon != null) AsyncArticleImage(
                    "https://raw.githubusercontent.com/Caceras/ai-news-kotlin/main/content/media/logos/$icon.${if (icon == "primeintellect") "jpg" else "png"}",
                    null, Modifier.matchParentSize(), aspectRatio = null, fit = true,
                    fixedSide = Measure.modelMark - Space.xs * 2)
                else Text(model.maker.split(" ").take(2).joinToString("") { it.take(1) }.uppercase(),
                    style = Brief.type.button, color = c.ink)
            }
            Spacer(Modifier.width(Space.m))
            Column(Modifier.weight(1f)) {
                Text(model.name, style = Brief.type.rowTitle, color = c.ink)
                Text(model.maker, style = Brief.type.meta, color = c.inkMuted)
            }
            if (metric != null) Text(metric, style = Brief.type.button, color = c.ink, modifier = Modifier.padding(start = Space.s))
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
