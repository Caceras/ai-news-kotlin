package com.caceras.aibrief

import com.caceras.aibrief.data.Author
import com.caceras.aibrief.data.BoardRow
import com.caceras.aibrief.data.EditionExtras
import com.caceras.aibrief.data.Entity
import com.caceras.aibrief.data.EntityKind
import com.caceras.aibrief.data.ModelListing
import com.caceras.aibrief.data.ModelReview
import com.caceras.aibrief.data.NewsArticle
import com.caceras.aibrief.data.StorySearch
import com.caceras.aibrief.data.modelId
import com.caceras.aibrief.data.modelKey
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What a model makes. A reader picks one before comparing, since a voice and a chatbot share no scale. */
internal enum class Modality(val label: String, val board: String?) {
    TEXT("Text", "text"), IMAGE("Images", "image"), VIDEO("Video", "video"), VOICE("Voice", "speech"), OTHER("Other", null);

    companion object {
        fun of(outputs: List<String>): Modality = when {
            "video" in outputs -> VIDEO
            "image" in outputs -> IMAGE
            outputs.any { it == "speech" || it == "audio" || it == "music" } && "text" !in outputs -> VOICE
            "text" in outputs -> TEXT
            else -> OTHER
        }
    }
}

/** How the models are ordered. [explain] is shown when a reader asks what the number means. */
internal enum class RankBy(val label: String, val explain: String, val higherIsBetter: Boolean = true) {
    SCORE("Smartest", "The Artificial Analysis Intelligence Index combines many demanding tests into one number. " +
        "Each model is shown at its strongest setting. For images, video and voice the number comes from blind tests " +
        "where people choose the result they prefer."),
    OURS("Our score", "AI Brief's own mark out of ten. Quality counts for 60 percent, price per task for 20 and time per " +
        "task for 20. It is calculated from published measurements. It is not a hands-on test."),
    VALUE("Most for the money", "Intelligence points for each dollar a task costs. Small, cheap models do well here, even " +
        "when they cannot solve the hardest tasks."),
    COST("Cheapest", "What an average test task costs at the model's strongest setting. For images, video and voice it is " +
        "the list price for the amount shown.", higherIsBetter = false),
    TIME("Fastest", "Minutes to finish an average test task at the model's strongest setting.", higherIsBetter = false),
    POPULAR("Most used", "Text processed through OpenRouter in the last seven days, in trillions of tokens. It shows what " +
        "developers choose there. It does not cover the companies' own apps."),
    NEWEST("Newest", "The date the model was listed or released."),
    NAME("A to Z", "Every model in the catalogue, by name."),
}

/** Everything known about one model, gathered from the catalogue, the measurements and our review. */
internal class ModelCard(
    val name: String,
    val maker: String,
    val modality: Modality,
    val listing: ModelListing?,
    val row: BoardRow?,
    val tokens: Double?,
    val review: ModelReview?,
) {
    val id = modelId(name)
    val mark = markFor(name, maker)
    val open = listing?.openWeights == true || row?.open == true
    val released: Instant? = row?.released ?: listing?.listed
    val searchable = StorySearch.fold("$maker $name ${modality.label} ${listing?.outputs?.joinToString(" ").orEmpty()}")

    fun measure(by: RankBy): Double? = when (by) {
        RankBy.SCORE -> row?.score
        RankBy.OURS -> row?.rating
        RankBy.VALUE -> row?.score?.let { score -> row.cost?.takeIf { it > 0 }?.let { score / it } }
        RankBy.COST -> row?.cost
        RankBy.TIME -> row?.minutes
        RankBy.POPULAR -> tokens
        RankBy.NEWEST -> released?.epochSecond?.toDouble()
        RankBy.NAME -> 0.0
    }

    fun shown(by: RankBy): String? = when (by) {
        RankBy.NAME -> null
        RankBy.NEWEST -> released?.let { SHORT_DAY.format(it) }
        else -> measure(by)?.let { value ->
            when (by) {
                RankBy.OURS -> "%.1f".format(Locale.US, value)
                RankBy.COST -> money(value)
                RankBy.TIME -> "%.0f min".format(Locale.US, value)
                RankBy.POPULAR -> "%.1fT".format(Locale.US, value / 1e12)
                RankBy.VALUE -> if (value < 10) "%.1f".format(Locale.US, value) else "%.0f".format(Locale.US, value)
                else -> "%.0f".format(Locale.US, value)
            }
        }
    }

    companion object {
        private val SHORT_DAY = DateTimeFormatter.ofPattern("d MMM", Locale.US).withZone(ZoneOffset.UTC)
        fun money(value: Double) = if (value >= 100) "$%.0f".format(Locale.US, value) else "$%.2f".format(Locale.US, value)
    }
}

/** The directory, ready to show. Built once per edition on a worker thread. */
internal class DirectoryIndex(extras: EditionExtras) {
    val entities: List<Entity> = extras.entities
    val authors: List<Author> = extras.authors
    private val byId = entities.associateBy { it.id }
    private val authorById = authors.associateBy { it.id }
    val models: List<ModelCard>
    private val modelById: Map<String, ModelCard>
    private val makers: Map<String, Entity> = buildMap {
        entities.filter { it.kind == EntityKind.COMPANY }.forEach { company ->
            (listOf(company.name) + company.aliases).forEach { putIfAbsent(plain(it), company) }
        }
    }
    /** Relations read both ways: a person who names a company also appears on the company's page. */
    private val links: Map<String, List<String>> = buildMap<String, LinkedHashSet<String>> {
        entities.forEach { entity ->
            entity.related.filter { it in byId }.forEach { getOrPut(entity.id) { linkedSetOf() } += it }
        }
        entities.forEach { entity -> entity.related.filter { it in byId }.forEach { getOrPut(it) { linkedSetOf() } += entity.id } }
    }.mapValues { it.value.toList() }
    private val checked = extras.boards.mapValues { it.value.checkedAt }
    private val units = extras.boards.mapValues { it.value.unit }

    init {
        val listings = catalogue(extras.directory?.listings.orEmpty()).associateBy { modelKey(it.name) }
        val tokens = extras.boards["usage"]?.entries.orEmpty().associate { modelKey(it.name) to it.tokens }
        val measured = Modality.entries.filter { it.board != null }.flatMap { modality ->
            extras.boards[modality.board]?.entries.orEmpty().map { modelKey(it.name) to (modality to it) }
        }.distinctBy { it.first }.toMap()
        models = (measured.keys + listings.keys).map { key ->
            val listing = listings[key]
            val (modality, row) = measured[key] ?: (Modality.of(listing!!.outputs) to null)
            ModelCard(listing?.name ?: row!!.name, listing?.maker ?: row!!.maker, modality, listing, row, tokens[key],
                extras.reviews[key])
        }.distinctBy { it.id }
        modelById = models.associateBy { it.id }
    }

    fun entity(id: String): Entity? = byId[id]
    fun model(id: String): ModelCard? = modelById[id]
    fun author(id: String?): Author? = id?.let(authorById::get)
    fun checkedAt(modality: Modality, by: RankBy): Instant? =
        if (by == RankBy.POPULAR) checked["usage"] else checked[modality.board]
    fun unit(modality: Modality): String? = units[modality.board]
    fun nameOf(id: String): String? = byId[id]?.name ?: modelById[id]?.name
    fun logoOf(id: String): String? = byId[id]?.logo ?: modelById[id]?.mark
    fun makerOf(model: ModelCard): Entity? = makers[plain(model.maker)]
    /** The company behind a tool or a person, for the small logo under the name. */
    fun companyOf(entity: Entity): Entity? =
        if (entity.kind == EntityKind.COMPANY) null else entity.related.firstNotNullOfOrNull { id -> byId[id]?.takeIf { it.kind == EntityKind.COMPANY } }
    fun related(id: String): List<Entity> = links[id].orEmpty().mapNotNull(byId::get)

    /** A company's models, measured ones first and then the newest. */
    fun modelsBy(company: Entity): List<ModelCard> = models.filter { makerOf(it)?.id == company.id }
        .sortedWith(compareByDescending<ModelCard> { it.row?.score != null && it.modality == Modality.TEXT }
            .thenByDescending { it.released ?: Instant.MIN })

    /** Only the orders that have figures for this kind of model. */
    fun ordersFor(modality: Modality): List<RankBy> = RankBy.entries.filter { by ->
        by == RankBy.NEWEST || by == RankBy.NAME || models.count { it.modality == modality && it.measure(by) != null } >= 3
    }

    fun ranked(modality: Modality, by: RankBy): List<ModelCard> {
        val pool = models.filter { it.modality == modality && (by == RankBy.NAME || it.measure(by) != null) }
        return when {
            by == RankBy.NAME -> pool.sortedBy { it.name.lowercase() }
            by.higherIsBetter -> pool.sortedByDescending { it.measure(by) }
            else -> pool.sortedBy { it.measure(by) }
        }
    }

    /** Entries people read about right now come first; the rest follow by name. */
    fun entries(kind: EntityKind?, stories: List<NewsArticle>): List<Entity> {
        val mentions = HashMap<String, Int>()
        val newest = stories.maxOfOrNull { it.publishedAt } ?: Instant.EPOCH
        stories.filter { it.publishedAt > newest - RECENT }.forEach { story -> story.entities.forEach { mentions.merge(it, 1, Int::plus) } }
        return entities.filter { kind == null || it.kind == kind }
            .sortedWith(compareByDescending<Entity> { mentions[it.id] ?: 0 }.thenBy { it.kind }.thenBy { it.name.lowercase() })
    }

    /** Entries and models whose name holds every word typed. Entries come first, then the newest models. */
    fun search(query: String): Pair<List<Entity>, List<ModelCard>> {
        val words = StorySearch.wordsOf(query)
        if (words.isEmpty()) return emptyList<Entity>() to emptyList()
        val first = StorySearch.fold(query)
        return entities.filter { e -> words.all { it in e.searchable } }.sortedBy { !it.searchable.startsWith(first) } to
            models.filter { m -> words.all { it in m.searchable } }.sortedByDescending { it.released ?: Instant.MIN }
    }

    private companion object {
        val RECENT: Duration = Duration.ofDays(14)
        fun plain(name: String) = name.lowercase().filter { it.isLetterOrDigit() }
    }
}
