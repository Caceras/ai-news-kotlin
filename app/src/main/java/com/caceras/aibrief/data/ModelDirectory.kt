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
    // Construct sort keys on the repository dispatcher, once per listing.
    internal val nameKey = name.lowercase()
    internal val makerKey = maker.lowercase()
    internal val priceKey = inputPrice?.toBigDecimalOrNull()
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
}
