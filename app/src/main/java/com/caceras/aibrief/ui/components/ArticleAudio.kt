package com.caceras.aibrief.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.caceras.aibrief.data.NewsArticle
import com.caceras.aibrief.data.PostBlock
import com.caceras.aibrief.ui.theme.Brief
import com.caceras.aibrief.ui.theme.BriefShapes
import com.caceras.aibrief.ui.theme.Space
import java.text.BreakIterator
import java.util.Locale
import kotlin.math.roundToInt

/** Short utterances make pause/resume work even on engines without word callbacks. */
internal fun narration(article: NewsArticle): List<String> {
    val passages = buildList {
        add(article.sectionLabel())
        add(article.title)
        add(article.summary)
        article.blocks.forEach { block ->
            when (block) {
                is PostBlock.Paragraph -> add(block.text)
                is PostBlock.Heading -> if (!block.text.startsWith("Sources", true)) add(block.text)
                is PostBlock.Quote -> { add(block.text); block.attribution?.let(::add) }
                is PostBlock.Bullets -> addAll(block.items)
                is PostBlock.Image, is PostBlock.Link, is PostBlock.Video -> Unit
            }
        }
    }
    val sentences = BreakIterator.getSentenceInstance(Locale.US)
    return buildList {
        for (text in passages) {
            val spoken = text.replace("→", " to ")
            sentences.setText(spoken)
            var start = sentences.first()
            var end = sentences.next()
            while (end != BreakIterator.DONE) {
                val line = spoken.substring(start, end).trim()
                if (line.isNotEmpty()) addAll(line.chunked(2800))
                start = end
                end = sentences.next()
            }
        }
    }
}

internal class Narrator(private val context: Context, val parts: List<String>) {
    private val handler = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes).setOnAudioFocusChangeListener({ if (it < 0) pause() }, handler).build()
    private var engine: TextToSpeech? = null
    private var sequence = 0
    private var index by mutableIntStateOf(0)
    var playing by mutableStateOf(false)
        private set
    var pending by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    var paused by mutableStateOf(false)
        private set
    val progress get() = index.toFloat() / parts.size.coerceAtLeast(1)
    val minutes = (parts.sumOf { it.split(Regex("\\s+")).size } / 155f).roundToInt().coerceAtLeast(1)

    fun toggle() {
        if (playing) return pause()
        if (pending) return
        failed = false
        if (engine != null) return play()
        pending = true
        val attempt = ++sequence
        engine = TextToSpeech(context) { status ->
            handler.post {
                if (sequence != attempt) return@post
                pending = false
                val tts = engine ?: return@post fail()
                if (status != TextToSpeech.SUCCESS || tts.setLanguage(Locale.US) < 0) return@post fail()
                tts.setAudioAttributes(attributes)
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String) = Unit
                    override fun onDone(id: String) {
                        handler.post {
                            if (id == sequence.toString() && playing) {
                                index++
                                if (index >= parts.size) stop() else speak()
                            }
                        }
                    }
                    @Deprecated("Required by the Android speech service")
                    override fun onError(id: String) {
                        handler.post { if (id == sequence.toString()) fail() }
                    }
                })
                play()
            }
        }
        handler.postDelayed({ if (pending && sequence == attempt) fail() }, 10000)
    }

    private fun play() {
        if (audio?.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return fail()
        playing = true
        paused = false
        speak()
    }

    private fun speak() {
        if (engine?.speak(parts[index], TextToSpeech.QUEUE_FLUSH, null, (++sequence).toString())
            != TextToSpeech.SUCCESS) fail()
    }

    fun pause() {
        if (!playing && !pending) return
        ++sequence
        paused = true
        playing = false
        engine?.stop()
        if (pending) { engine?.shutdown(); engine = null; pending = false }
        audio?.abandonAudioFocusRequest(focus)
    }

    fun stop() {
        pause()
        index = 0
        paused = false
    }

    fun close() {
        stop()
        engine?.shutdown()
        engine = null
        handler.removeCallbacksAndMessages(null)
    }

    private fun fail() {
        close()
        failed = true
    }
}

@Composable
internal fun rememberNarrator(article: NewsArticle): Narrator {
    val context = LocalContext.current.applicationContext
    val narrator = remember(article) { Narrator(context, narration(article)) }
    DisposableEffect(narrator) { onDispose { narrator.close() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { narrator.pause() }
    return narrator
}

@Composable
internal fun ListenControl(player: Narrator) {
    val c = Brief.colors
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = player::toggle, enabled = !player.pending, shape = BriefShapes.pill,
                colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.card),
                contentPadding = PaddingValues(horizontal = Space.gutter, vertical = Space.m)) {
                Icon(if (player.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, Modifier.size(18.dp))
                Spacer(Modifier.width(Space.s))
                Text(when {
                    player.pending -> "Starting…"
                    player.playing -> "Pause"
                    player.paused -> "Resume"
                    player.failed -> "Retry"
                    else -> "Listen  ·  ~${player.minutes} min"
                }, style = Brief.type.button)
            }
            if (player.playing || player.paused) {
                Spacer(Modifier.width(Space.m))
                LinearProgressIndicator(progress = { player.progress }, modifier = Modifier.weight(1f),
                    color = c.ink, trackColor = c.rule)
                IconButton(onClick = player::stop) { Icon(Icons.Filled.Stop, "Stop listening", tint = c.ink) }
            }
        }
        if (player.failed) Text("Couldn’t play audio. Check the English voice in Android’s text-to-speech settings, then retry.",
            style = Brief.type.meta, color = c.inkMuted)
    }
}
