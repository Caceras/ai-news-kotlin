package com.caceras.aibrief

import com.caceras.aibrief.data.ModelListing

private val routeSuffix = Regex("""(?i)(?:\s*\((?:batch|tee|free|latest|online|nitro|exacto)\)|\s+latest)+$""")
private val latest = Regex("""(?i)(?:^|[\s/_-])latest(?:$|[\s:(])""")

/** Collapse delivery methods before search, ranking or sorting. A rolling
 * pointer is not a release. Keep version, date, size and modality qualifiers. */
internal fun catalogue(rows: List<ModelListing>): List<ModelListing> {
    val releases = rows.asSequence()
        .filterNot { it.id.startsWith("~") || it.id.startsWith("openrouter/") ||
            latest.containsMatchIn(it.id) || latest.containsMatchIn(it.name) }
        .groupBy { it.id.substringBefore(':').lowercase() }
        .values.map { routes ->
            val model = routes.minBy { route ->
                when {
                    ':' !in route.id && !routeSuffix.containsMatchIn(route.name) -> 0
                    route.id.endsWith(":free") -> 1
                    else -> 2
                }
            }
            val name = model.name.replace(routeSuffix, "").trim().ifEmpty { model.name }
            if (name == model.name) model else model.copy(name = name)
        }
    return releases.groupBy { it.makerKey to it.nameKey }.values.map { versions ->
        versions.firstOrNull { ':' !in it.id } ?: versions.first()
    }
}

// Only names with corresponding bundled assets can become image paths.
private val knownMarks = """
    primeintellect scaledown deepgram openai google anthropic meta kimi gemini deepmind claude deepseek qwen mistral zai
    nvidia perplexity recraft cohere minimax bfl aws microsoft bytedance elevenlabs fishaudio liquid
    voyage tencent alibaba openrouter aionlabs typesafeai cloudflare morph upstage baseten stepfun
    assemblyai xiaomimimo krea sakana xai baai baidu perceptron runway reka relace langchain grok
    huggingface ideogram stability luma adobe github apple flux sora
    antdigital canopylabs celeris elorian fireworks gemma gryphe hexgrad heygen ibm inferencenet
    jaredpalmer kt levanto ling magicpath moondream motiftechnologies naceai nanobanana nexagi nousresearch
    parallel particleai prismml radixark recursive reflection respan ricursive sao10k sentencetransformers
    sesame sourceful speechify tbc thedrummer thinkingmachines tng together venice writer
""".trim().split(Regex("""\s+""")).toSet()
private val brandAlias = mapOf("moonshotai" to "kimi", "moonshot" to "kimi", "blackforestlabs" to "bfl",
    "amazon" to "aws", "microsoftai" to "microsoft", "bytedanceseed" to "bytedance",
    "liquidai" to "liquid", "voyageaibymongodb" to "voyage", "xiaomi" to "xiaomimimo",
    "rekaai" to "reka", "typesafe" to "typesafeai", "googledeepmind" to "deepmind", "metaai" to "meta",
    "nous" to "nousresearch", "spacexsi" to "xai", "spacexai" to "xai", "klingai" to "kling", "inclusionai" to "ling",
    "thenlper" to "huggingface", "intfloat" to "huggingface")

private val familyMarks = setOf("gemini", "gemma", "claude", "kimi", "grok", "qwen", "sora", "flux")

/** The bundled logo for a model: its family's own mark when there is one, otherwise its maker's. */
internal fun markFor(name: String, maker: String): String? {
    val brand = maker.lowercase().filter { it.isLetterOrDigit() }
    val model = name.lowercase()
    if (brand == "google" && model.startsWith("nano banana")) return "nanobanana"
    val family = model.substringBefore(" ").substringBefore("-").trimEnd { it.isDigit() || it == '.' }
    return family.takeIf { it in familyMarks } ?: brandAlias[brand] ?: brand.takeIf { it in knownMarks }
}

internal fun ModelListing.mark(): String? = markFor(name, maker)

internal fun List<String>.modalities(): String =
    filter { it.isNotBlank() }.distinct().joinToString(", ").replaceFirstChar { it.uppercase() }

internal fun ModelListing.rates(): String? = when {
    inputPrice == null && outputPrice == null -> null
    inputPrice == "0.00" && outputPrice == "0.00" -> "Free"
    else -> listOfNotNull(inputPrice?.let { "$$it in" }, outputPrice?.let { "$$it out" }).joinToString(" · ")
}

