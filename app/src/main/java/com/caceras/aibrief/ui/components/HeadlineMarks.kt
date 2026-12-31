package com.caceras.aibrief.ui.components

/** Names a headline can hold and the bundled logo that belongs to each. Wide wordmarks (Sony, AMD) are left out: they blur at this size. */
private val headlineBrands = mapOf(
    "OpenAI" to "openai", "ChatGPT" to "openai", "GPT" to "openai", "Sora" to "sora",
    "Anthropic" to "anthropic", "Claude" to "claude",
    "Google Docs" to "googledocs", "Google DeepMind" to "deepmind", "DeepMind" to "deepmind", "Google" to "google",
    "Gemini" to "gemini", "Gemma" to "gemma", "NotebookLM" to "notebooklm", "Nano Banana" to "nanobanana",
    "Meta" to "meta", "Grok" to "grok", "xAI" to "xai", "SpaceXSI" to "xai",
    "Microsoft" to "microsoft", "Windows" to "microsoft", "GitHub" to "github", "Copilot" to "copilot",
    "Apple" to "apple", "Nvidia" to "nvidia", "Adobe" to "adobe",
    "PlayStation" to "playstation",
    "Mistral" to "mistral", "DeepSeek" to "deepseek", "Qwen" to "qwen", "Alibaba" to "alibaba", "ByteDance" to "bytedance",
    "Tencent" to "tencent", "Baidu" to "baidu", "Kimi" to "kimi", "Moonshot" to "kimi", "MiniMax" to "minimax",
    "Perplexity" to "perplexity", "Hugging Face" to "huggingface", "Cohere" to "cohere", "ElevenLabs" to "elevenlabs",
    "Midjourney" to "midjourney", "Suno" to "suno", "Ollama" to "ollama", "OpenRouter" to "openrouter", "Hermes" to "hermesagent",
    "EU" to "flageu",
)
private val brandNames = Regex("(?<![\\p{L}\\p{N}])(" +
    headlineBrands.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) } + ")(?![\\p{L}\\p{N}]|-[a-z])")
private const val MOST = 3

/**
 * Where a headline shows a logo, and which: right before each company or tool it names, once each.
 * A story whose headline names none shows its own [fallback] first, if it has one.
 */
internal fun headlineMarks(text: String, fallback: String?): List<Pair<Int, String>> =
    brandNames.findAll(text).map { it.range.first to headlineBrands.getValue(it.value) }.distinctBy { it.second }.take(MOST).toList()
        .ifEmpty { listOfNotNull(fallback?.let { 0 to it }) }
