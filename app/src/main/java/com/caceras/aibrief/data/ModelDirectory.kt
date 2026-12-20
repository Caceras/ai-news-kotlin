package com.caceras.aibrief.data

import java.time.Instant
import java.util.Base64
import java.util.zip.GZIPInputStream
import org.json.JSONArray
import org.json.JSONObject

data class ModelListing(
    val id: String,
    val name: String,
    val maker: String,
    val inputs: List<String>,
    val outputs: List<String>,
    val listed: Instant?,
    val context: Int?,
    val openWeights: Boolean,
    val inputPrice: String?,
    val outputPrice: String?,
    val reference: String?,
) {
    val source get() = reference ?: "https://openrouter.ai/$id"
    private val searchable = StorySearch.fold("$maker $name $id ${inputs.joinToString(" ")} ${outputs.joinToString(" ")}")
    fun matches(words: List<String>, output: String?) =
        (output == null || output in outputs) && words.all { it in searchable }
}

data class ModelDirectory(val checked: Instant, val listings: List<ModelListing>) {
    companion object {
        // Keep the entire daily directory in the same small, cacheable edition as the news.
        fun parse(json: JSONObject): ModelDirectory {
            val bytes = Base64.getDecoder().decode(json.getString("gzip"))
            val rows = JSONArray(GZIPInputStream(bytes.inputStream()).use { requireNotNull(readBoundedText(it)) })
            val models = List(rows.length()) { index ->
                val row = rows.getJSONObject(index)
                fun price(key: String) = row.optString(key).toBigDecimalOrNull()
                    ?.takeIf { it.scale() in -12..20 && it.signum() >= 0 }
                    ?.movePointRight(6)?.stripTrailingZeros()
                    ?.let { it.setScale(maxOf(2, it.scale())).toPlainString() }
                val reference = row.optString("url").takeIf { it.startsWith("https://") }
                ModelListing(row.getString("id"), row.getString("name"), row.getString("maker"),
                    row.getString("input").split(','), row.getString("output").split(','),
                    row.optLong("listed").takeIf { it > 0 }?.let(Instant::ofEpochSecond),
                    row.optInt("context").takeIf { it > 0 }, row.optBoolean("open"),
                    price("prompt"), price("completion"), reference)
            }
            require(models.distinctBy { it.id }.size == models.size)
            require(models.count { it.reference == null } == json.getInt("count"))
            return ModelDirectory(Instant.parse(json.getString("checkedAt")), models)
        }
    }

    /** A dated, sourced listing digest. Never present a router listing as a vendor launch. */
    fun briefing(): NewsArticle? {
        val recent = listings.filter { it.listed != null && !it.id.startsWith("~") &&
            !it.id.startsWith("openrouter/") && ':' !in it.id }.distinctBy { it.id }.take(4)
        val first = recent.firstOrNull() ?: return null
        val date = first.listed ?: return null
        val detail = recent.map { model ->
            val outputs = model.outputs.joinToString(" and ")
            val inputs = model.inputs.joinToString(", ")
            val size = model.context?.let { " · ${"%,d".format(java.util.Locale.US, it)} tokens" }.orEmpty()
            "${model.maker} · ${model.name} — $inputs → $outputs$size"
        }
        val summary = when {
            first.context != null && first.outputs == listOf("text") -> {
                val tokens = "%,d".format(java.util.Locale.US, first.context)
                val kind = if (first.openWeights) "open-weight " else ""
                "${first.maker}’s ${kind}model has a $tokens-token context window."
            }
            else -> "${first.maker}’s model produces ${first.outputs.joinToString(" and ")} from ${first.inputs.joinToString(", ")}."
        }
        return NewsArticle(
            id = "listing-${first.id}-${date.epochSecond}", title = "OpenRouter adds ${first.name}",
            source = "OpenRouter", author = "AI Brief · Automated roundup", url = "",
            publishedAt = date, category = NewsCategory.PRODUCTS, format = StoryFormat.RELEASE,
            imageUrl = "https://raw.githubusercontent.com/Caceras/ai-news-kotlin/main/content/media/2026-11-05-model-card.webp",
            imageCredit = "Illustration by AI Brief",
            summary = summary,
            blocks = buildList {
                if (first.inputPrice != null && first.outputPrice != null) {
                    add(PostBlock.Paragraph("OpenRouter lists ${first.name} at $${first.inputPrice} per million input tokens and $${first.outputPrice} per million output tokens for text. Other media may cost extra."))
                }
                add(PostBlock.Paragraph("The date above marks the newest OpenRouter listing. A model may have been available elsewhere earlier."))
                add(PostBlock.Heading("New on OpenRouter"))
                add(PostBlock.Bullets(detail))
                add(PostBlock.Paragraph("Token counts show the published context window. Each listing below has the provider’s current pricing and limits."))
                recent.forEach { add(PostBlock.Link(it.name, it.source)) }
            },
        )
    }
}
