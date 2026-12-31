package com.caceras.aibrief.ui.components

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HeadlineMarksTest {
    private fun logos(text: String, fallback: String? = null) = headlineMarks(text, fallback).map { it.second }

    @Test fun eachNameGetsItsLogoRightBeforeIt() {
        val title = "Google lost Gemini code over Christmas"
        assertEquals(listOf(0 to "google", title.indexOf("Gemini") to "gemini"), headlineMarks(title, "google"))
    }

    @Test fun theLongestNameWins() = assertEquals(listOf("gemini", "googledocs"), logos("How to get Gemini out of your Google Docs"))

    @Test fun aNameIsMarkedOnce() = assertEquals(listOf("claude"), logos("Claude asks Claude"))

    @Test fun partsOfWordsAreLeftAlone() {
        assertEquals(emptyList<String>(), logos("Metaphors, Googled answers and a meta-analysis"))
        assertEquals(listOf("grok", "claude"), logos("Grok's makers reportedly trained it on Claude"))
        assertEquals(listOf("openai"), logos("GPT-6.3 Astra checks a chess move"))
    }

    @Test fun aHeadlineWithoutNamesShowsTheStorysOwnLogo() {
        assertEquals(listOf(0 to "lean"), headlineMarks("A proof nobody has read", "lean"))
        assertEquals(emptyList<Pair<Int, String>>(), headlineMarks("Pick up the phone", null))
    }

    @Test fun everyLogoIsBundled() {
        val names = listOf("OpenAI", "Sora", "Anthropic", "Claude", "Google Docs", "DeepMind", "Google", "Gemini", "Gemma", "NotebookLM",
            "Nano Banana", "Meta", "Grok", "xAI", "Microsoft", "GitHub", "Copilot", "Apple", "Nvidia", "Adobe", "PlayStation",
            "Mistral", "DeepSeek", "Qwen", "Alibaba", "ByteDance", "Tencent", "Baidu", "Kimi", "MiniMax", "Perplexity", "Hugging Face", "Cohere",
            "ElevenLabs", "Midjourney", "Suno", "Ollama", "OpenRouter", "Hermes", "EU")
        names.forEach { name ->
            val logo = logos(name).single()
            assertTrue("$name has no file $logo.png", File("../content/media/logos/$logo.png").exists())
        }
    }
}
