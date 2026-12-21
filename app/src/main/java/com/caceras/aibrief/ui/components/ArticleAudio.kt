package com.caceras.aibrief.ui.components

import android.content.ComponentName
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.caceras.aibrief.data.NewsArticle
import com.caceras.aibrief.ui.theme.Brief
import com.caceras.aibrief.ui.theme.BriefShapes
import com.caceras.aibrief.ui.theme.Space
import com.caceras.aibrief.ui.theme.Measure
import kotlinx.coroutines.delay

class Radio : Player.Listener {
    var connect by mutableStateOf(AudioService.running)
    var pending by mutableStateOf<NewsArticle?>(null)
    var connectionError by mutableStateOf<String?>(null)

    var controller by mutableStateOf<MediaController?>(null)
    var id by mutableStateOf<String?>(null)
    var title by mutableStateOf("")
    var playing by mutableStateOf(false)
    var buffering by mutableStateOf(false)
    var failed by mutableStateOf(false)
    var duration by mutableLongStateOf(0)
    var position by mutableLongStateOf(0)
    var expanded by mutableStateOf(false)

    fun sync(player: Player) {
        id = player.currentMediaItem?.mediaId
        title = player.mediaMetadata.title?.toString().orEmpty()
        failed = player.playerError != null
        buffering = player.playbackState == Player.STATE_BUFFERING
        playing = player.playWhenReady && !failed && player.playbackState != Player.STATE_ENDED
        duration = player.duration.coerceAtLeast(0)
        position = player.currentPosition.coerceIn(0, duration)
        if (id == null) expanded = false
    }

    override fun onEvents(player: Player, events: Player.Events) = sync(player)

    fun select(article: NewsArticle) {
        val url = article.audioUrl ?: return
        connectionError = null
        val player = controller
        if (player == null) {
            pending = article
            connect = true
            return
        }
        if (article.id == id) return toggle()
        val metadata = MediaMetadata.Builder().setTitle(article.title).setArtist("AI Brief").build()
        player.setMediaItem(MediaItem.Builder().setMediaId(article.id).setUri(url)
            .setMediaMetadata(metadata).build())
        player.prepare()
        player.play()
    }

    fun toggle() {
        val player = controller ?: return
        if (playing) player.pause() else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
    }

    fun stop() {
        controller?.stop()
        controller?.clearMediaItems()
        expanded = false
    }
}

@Composable
fun rememberRadio(): Radio {
    val context = LocalContext.current.applicationContext
    val radio = remember { Radio() }
    if (!radio.connect) return radio
    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, AudioService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        var disposed = false
        future.addListener({
            if (!disposed) runCatching { future.get() }.onSuccess {
                radio.controller = it
                it.addListener(radio)
                radio.sync(it)
                val request = radio.pending
                radio.pending = null
                if (request != null && (request.id != radio.id || !radio.playing)) radio.select(request)
            }.onFailure {
                radio.connectionError = radio.pending?.id
                radio.pending = null
                radio.connect = false
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            disposed = true
            radio.controller?.removeListener(radio)
            MediaController.releaseFuture(future)
        }
    }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, radio.playing, radio.id) {
        if (!radio.playing) return@LaunchedEffect
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (radio.playing) {
                radio.controller?.let { radio.position = it.currentPosition.coerceIn(0, radio.duration) }
                delay(450)
            }
        }
    }
    return radio
}

@Composable
fun ListenControl(article: NewsArticle, radio: Radio) {
    if (article.audioUrl == null) return
    val c = Brief.colors
    val same = radio.id == article.id
    val paused = same && !radio.playing
    // Reserve the widest label at the current reader font scale.
    // Retry, Play and Pause must leave exactly the same space for the date.
    val measurer = rememberTextMeasurer()
    val style = Brief.type.button
    val density = LocalDensity.current
    val labelWidth = remember(measurer, style, density) {
        with(density) {
            listOf("Listen", "Retry", "Play", "Pause").maxOf {
                measurer.measure(it, style, maxLines = 1).size.width
            }.toDp()
        }
    }
    val starting = radio.pending?.id == article.id
    Button(onClick = { radio.select(article) }, enabled = !starting,
        colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.paper),
        shape = BriefShapes.pill, contentPadding = PaddingValues(horizontal = Space.m)) {
        Row(Modifier.widthIn(min = labelWidth + Space.xs + 19.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (starting) CircularProgressIndicator(Modifier.size(19.dp).semantics {
                contentDescription = "Starting audio"
            }, strokeWidth = Space.xxs, color = c.ink)
            else Icon(if (same && radio.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, Modifier.size(19.dp))
            Spacer(Modifier.width(Space.xs))
            Text(when {
                radio.connectionError == article.id -> "Retry"
                !same -> "Listen"
                radio.failed -> "Retry"
                paused -> "Play"
                else -> "Pause"
            }, style = style, maxLines = 1)
        }
    }
}

private fun clock(ms: Long): String = "${ms / 60000}:${(ms / 1000 % 60).toString().padStart(2, '0')}"

@Composable
private fun Transport(radio: Radio, large: Boolean = false) {
    val c = Brief.colors
    FilledIconButton(onClick = radio::toggle, modifier = Modifier.size(if (large) 64.dp else 48.dp),
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = c.ink, contentColor = c.paper)) {
        if (radio.failed) Icon(Icons.Filled.Refresh, "Retry audio")
        else if (radio.playing) Icon(Icons.Filled.Pause, "Pause narration")
        else Icon(Icons.Filled.PlayArrow, "Play narration")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FloatingRadio(radio: Radio, modifier: Modifier, articles: List<NewsArticle>, open: (NewsArticle) -> Unit) {
    val c = Brief.colors
    if (radio.id == null) return
    Surface(modifier.widthIn(max = Measure.text).fillMaxWidth(), shape = BriefShapes.card, color = c.card,
        border = BorderStroke(Space.hairline, c.rule), shadowElevation = 4.dp) {
        Row(Modifier.padding(start = Space.m, end = Space.xs, top = Space.s, bottom = Space.s),
            verticalAlignment = Alignment.CenterVertically) {
            // One line and one track in every state, including offline at
            // large font scales. The transport stays under the same finger.
            val status = when {
                radio.failed -> "Can’t play audio"
                radio.buffering || radio.duration == 0L -> "Loading audio…"
                else -> null
            }
            Column(Modifier.weight(1f).heightIn(min = Space.touch)
                .clickable(role = Role.Button, onClickLabel = "Open player") { radio.expanded = true }
                .semantics { if (status != null) stateDescription = status + ", " + radio.title }
                .padding(horizontal = Space.xs), verticalArrangement = Arrangement.Center) {
                Text(status ?: radio.title, style = Brief.type.button, color = c.ink,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(Space.xs))
                Box(Modifier.fillMaxWidth().height(Space.xxs).background(c.rule).drawBehind {
                    val duration = radio.duration
                    if (duration > 0) {
                        val fraction = (radio.position.toFloat() / duration).coerceIn(0f, 1f)
                        drawRect(c.ink, size = Size(size.width * fraction, size.height))
                    }
                })
            }
            Spacer(Modifier.width(Space.m))
            Transport(radio)
            IconButton(onClick = radio::stop) { Icon(Icons.Filled.Close, "Close player", tint = c.inkMuted) }
        }
    }
    if (radio.expanded) ModalBottomSheet(onDismissRequest = { radio.expanded = false }, containerColor = c.card,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        var dragging by remember(radio.id) { mutableStateOf<Float?>(null) }
        val value = dragging ?: radio.position.toFloat()
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Space.l).navigationBarsPadding()) {
            Text(radio.title, style = Brief.type.headline, color = c.ink,
                modifier = Modifier.clickable(role = Role.Button, onClickLabel = "Open article") {
                    articles.find { it.id == radio.id }?.let { radio.expanded = false; open(it) }
                })
            Spacer(Modifier.height(Space.m))
            Slider(value, { dragging = it }, enabled = radio.duration > 0,
                valueRange = 0f..radio.duration.coerceAtLeast(1).toFloat(),
                onValueChangeFinished = {
                    dragging?.let {
                        radio.position = it.toLong()
                        radio.controller?.seekTo(radio.position)
                    }
                    dragging = null
                }, modifier = Modifier.semantics { contentDescription = "Seek" },
                colors = SliderDefaults.colors(thumbColor = c.ink, activeTrackColor = c.ink, inactiveTrackColor = c.rule))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(clock(value.toLong()), style = Brief.type.meta, color = c.inkMuted)
                Text("−"+clock((radio.duration-value.toLong()).coerceAtLeast(0)), style = Brief.type.meta, color = c.inkMuted)
            }
            Row(Modifier.fillMaxWidth().padding(vertical = Space.l), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly) {
                TextButton(onClick = { radio.controller?.seekBack() }, modifier = Modifier.semantics {
                    contentDescription = "Back 15 seconds"
                }) { Text("−15 s", style = Brief.type.button, color = c.ink) }
                Transport(radio, large = true)
                TextButton(onClick = { radio.controller?.seekForward() }, modifier = Modifier.semantics {
                    contentDescription = "Forward 15 seconds"
                }) { Text("+15 s", style = Brief.type.button, color = c.ink) }
            }
            articles.filter { it.audioUrl != null && it.id != radio.id }.take(2).forEach { next ->
                Rule()
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { radio.select(next) }
                    .padding(vertical = Space.gutter), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.PlayArrow, null, tint = c.ink)
                    Spacer(Modifier.width(Space.s))
                    Text(next.title, style = Brief.type.button, color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(Space.m))
        }
    }
}
