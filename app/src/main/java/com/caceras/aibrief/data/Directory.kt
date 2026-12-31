package com.caceras.aibrief.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.json.JSONArray
import org.json.JSONObject

/** What a directory entry is. Models are not listed here: they come from the live catalogue. */
enum class EntityKind(val key: String, val label: String, val one: String) {
    COMPANY("company", "Companies", "Company"),
    TOOL("tool", "Tools", "Tool"),
    PERSON("person", "People", "Person"),
    ORGANISATION("organisation", "Organisations", "Organisation"),
    CONCEPT("concept", "Concepts", "Concept"),
}

/** One entry with a page of its own. Written in `content/entities.json`. */
data class Entity(
    val id: String,
    val kind: EntityKind,
    val name: String,
    /** A few words under the name, such as "AI lab". */
    val type: String,
    val about: String,
    /** Name of a bundled logo, without the file ending. */
    val logo: String? = null,
    val facts: List<Pair<String, String>> = emptyList(),
    val related: List<String> = emptyList(),
    /** Other names, used for search and for matching the maker of a model. */
    val aliases: List<String> = emptyList(),
) {
    internal val searchable = StorySearch.fold("$name $type ${kind.one} ${aliases.joinToString(" ")}")

    companion object {
        fun parseAll(array: JSONArray?): List<Entity> = array.objects().mapNotNull { json ->
            Entity(
                id = json.word("id") ?: return@mapNotNull null,
                kind = EntityKind.entries.firstOrNull { it.key == json.optString("kind") } ?: return@mapNotNull null,
                name = json.word("name") ?: return@mapNotNull null,
                type = json.word("type").orEmpty(),
                about = json.word("about").orEmpty(),
                logo = json.word("logo")?.takeIf { LOGO.matches(it) },
                facts = json.optJSONArray("facts").arrays().mapNotNull { pair ->
                    if (pair.length() == 2) pair.optString(0) to pair.optString(1) else null
                },
                related = json.optJSONArray("related").words(),
                aliases = json.optJSONArray("aliases").words(),
            )
        }.distinctBy { it.id }

        private val LOGO = Regex("[a-z0-9]{1,40}")
    }
}

/** One of AI Brief's AI writers. The portrait is a small pixel drawing carried as text. */
data class Author(
    val id: String,
    val name: String,
    val beat: String,
    val about: String,
    val portrait: PixelArt,
) {
    companion object {
        fun parseAll(array: JSONArray?): List<Author> = array.objects().mapNotNull { json ->
            val palette = json.optJSONObject("palette") ?: return@mapNotNull null
            val colours = palette.keys().asSequence().filter { it.length == 1 }
                .mapNotNull { key -> colour(palette.optString(key))?.let { key[0] to it } }.toMap()
            Author(
                id = json.word("id") ?: return@mapNotNull null,
                name = json.word("name") ?: return@mapNotNull null,
                beat = json.word("beat").orEmpty(),
                about = json.word("about").orEmpty(),
                portrait = PixelArt(colour(json.optString("background")) ?: return@mapNotNull null,
                    json.optJSONArray("pixels").words().map { row -> row.map { colours[it] } }),
            )
        }.distinctBy { it.id }

        /** "#FFD9C2" as an opaque ARGB value. */
        internal fun colour(hex: String): Long? = hex.takeIf { Regex("#[0-9A-Fa-f]{6}").matches(it) }
            ?.let { 0xFF000000L or it.drop(1).toLong(16) }
    }
}

/** A square grid of colours on a plain background. Null leaves the background showing. */
data class PixelArt(val background: Long, val rows: List<List<Long?>>)

/** Our own words about a model. The mark out of ten is calculated and sits on the board row. */
data class ModelReview(val verdict: String, val best: String, val weak: String) {
    companion object {
        fun parseAll(json: JSONObject?): Map<String, ModelReview> = json?.keys()?.asSequence()?.mapNotNull { name ->
            val row = json.optJSONObject(name) ?: return@mapNotNull null
            row.word("verdict")?.let { modelKey(name) to ModelReview(it, row.word("best").orEmpty(), row.word("weak").orEmpty()) }
        }?.toMap().orEmpty()
    }
}

/** One measured model. Every figure is optional except the name, because sources differ in what they publish. */
data class BoardRow(
    val name: String,
    val maker: String,
    val score: Double? = null,
    val cost: Double? = null,
    val minutes: Double? = null,
    val speed: Double? = null,
    val priceIn: Double? = null,
    val priceOut: Double? = null,
    val context: Int? = null,
    val open: Boolean = false,
    val setting: String? = null,
    val rating: Double? = null,
    val released: Instant? = null,
    val tokens: Double? = null,
)

/** A ranking of one kind of model, or of use. */
data class Board(val checkedAt: Instant?, val entries: List<BoardRow>, val unit: String? = null) {
    companion object {
        fun parseAll(json: JSONObject?): Map<String, Board> = json?.keys()?.asSequence()?.mapNotNull { key ->
            val board = json.optJSONObject(key) ?: return@mapNotNull null
            val rows = board.optJSONArray("entries").objects().mapNotNull { row ->
                fun number(name: String) = row.optDouble(name).takeIf { it.isFinite() && it >= 0 }
                BoardRow(
                    name = row.word("name") ?: return@mapNotNull null,
                    maker = row.word("maker").orEmpty(),
                    score = number("score"), cost = number("cost"), minutes = number("minutes"), speed = number("speed"),
                    priceIn = number("priceIn"), priceOut = number("priceOut"),
                    context = row.optInt("context").takeIf { it > 0 }, open = row.optBoolean("open"),
                    setting = row.word("setting"), rating = number("rating"), tokens = number("tokens"),
                    released = row.word("released")?.let {
                        runCatching { LocalDate.parse(it).atStartOfDay(ZoneOffset.UTC).toInstant() }.getOrNull()
                    },
                )
            }
            if (rows.isEmpty()) null else key to Board(
                runCatching { Instant.parse(board.optString("checkedAt")) }.getOrNull(), rows, board.word("unit"))
        }?.toMap().orEmpty()
    }
}

/** The same model is written "GLM-5.4" by one source and "GLM 5.4" by another. */
internal fun modelKey(name: String): String = name.lowercase().filter { it.isLetterOrDigit() || it == '.' || it == '+' }

/** The address of a model's page: "Claude Opus 5.6" is `model/claude-opus-5.6`. */
internal fun modelId(name: String): String =
    "model/" + name.lowercase().map { if (it.isLetterOrDigit() || it == '.') it else '-' }.joinToString("")
        .replace(Regex("-+"), "-").trim('-')

private const val MAX_TEXT = 600
private fun JSONObject.word(key: String): String? =
    optString(key).trim().takeIf { it.isNotEmpty() && it != "null" && it.length <= MAX_TEXT }
private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
private fun JSONArray?.arrays(): List<JSONArray> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONArray(it) }
private fun JSONArray?.words(): List<String> =
    if (this == null) emptyList() else (0 until length()).map { optString(it) }.filter { it.isNotBlank() }
