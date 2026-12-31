package com.caceras.aibrief

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import com.caceras.aibrief.data.ForumPost
import com.caceras.aibrief.data.ForumSort
import com.caceras.aibrief.data.ForumThread
import com.caceras.aibrief.data.ReportReason
import com.caceras.aibrief.data.StorySearch
import com.caceras.aibrief.data.ago
import com.caceras.aibrief.ui.components.MainButton
import com.caceras.aibrief.ui.components.MarkedText
import com.caceras.aibrief.ui.components.MemberFace
import com.caceras.aibrief.ui.components.Note
import com.caceras.aibrief.ui.components.PageBar
import com.caceras.aibrief.ui.components.Rule
import com.caceras.aibrief.ui.components.SearchField
import com.caceras.aibrief.ui.components.TabHeader
import com.caceras.aibrief.ui.components.TabStrip
import com.caceras.aibrief.ui.components.TextAction
import com.caceras.aibrief.ui.components.cardDate
import com.caceras.aibrief.ui.components.column
import com.caceras.aibrief.ui.theme.Brief
import com.caceras.aibrief.ui.theme.BriefShapes
import com.caceras.aibrief.ui.theme.Measure
import com.caceras.aibrief.ui.theme.Space
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private const val BODY_MAX = 4000
private const val TITLE_MAX = 120
private const val NAME_MAX = 24

private fun Instant.short(): String {
    val zone = ZoneId.systemDefault()
    return ago(this, Instant.now()) { cardDate(it, zone, LocalDate.now(zone)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ForumScreen(state: ForumState, list: LazyListState, panel: Dp, active: Boolean, load: (ForumSort) -> Unit, doors: Doors) {
    var sort by rememberSaveable { mutableStateOf(ForumSort.LATEST) }
    LaunchedEffect(sort, active) { if (active) load(sort) }
    val current = state.lists[sort]
    var query by rememberSaveable { mutableStateOf("") }
    val all = state.visible(current?.value.orEmpty())
    val threads = remember(all, query) { all.matching(query) }
    BackHandler(enabled = active && query.isNotEmpty()) { query = "" }
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(current?.loading) { if (current?.loading == false) pulled = false }
    Column(Modifier.fillMaxSize()) {
        TabHeader("Forum") {
            MainButton("New thread", Modifier.padding(end = Space.m)) { doors.compose(null) }
        }
        TabStrip(ForumSort.entries, sort, { it.label }) { sort = it; list.requestScrollToItem(0) }
        if (all.isNotEmpty() || query.isNotEmpty()) SearchField(query, "Search the forum") { query = it; list.requestScrollToItem(0) }
        PullToRefreshBox(pulled && current?.loading == true, { pulled = true; load(sort) }, Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = Space.xl + panel)) {
                items(threads, key = { it.id }) { thread -> ThreadRow(thread) { doors.talk(thread.id) } }
                if (threads.isEmpty()) item("empty") {
                    Column(Modifier.column()) {
                        when {
                            current == null || current.loading -> Note("Looking for discussions…")
                            current.failed -> {
                                Note("Couldn't reach the forum.")
                                TextAction("Try again", Modifier.padding(horizontal = Space.l)) { load(sort) }
                            }
                            all.isNotEmpty() -> Note("No thread with those words.")
                            else -> {
                                Note(when (sort) {
                                    ForumSort.MINE -> "Discussions you take part in are collected here."
                                    ForumSort.OPEN -> "Every question has an answer right now."
                                    else -> "Nobody has said anything yet. Ask something, or comment on a story."
                                })
                                TextAction("Start a discussion", Modifier.padding(horizontal = Space.l)) { doors.compose(null) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Threads whose title, subject or author holds every word typed. */
internal fun List<ForumThread>.matching(query: String): List<ForumThread> {
    val words = StorySearch.wordsOf(query)
    if (words.isEmpty()) return this
    return filter { thread ->
        val text = StorySearch.fold("${thread.title} ${thread.subjectTitle.orEmpty()} ${thread.name}")
        words.all { it in text }
    }
}

@Composable
internal fun ThreadRow(thread: ForumThread, showSubject: Boolean = true, onClick: () -> Unit) {
    val c = Brief.colors
    Column(Modifier.column().clickable(role = Role.Button, onClickLabel = "Open discussion", onClick = onClick).padding(horizontal = Space.l)) {
        Row(Modifier.fillMaxWidth().padding(vertical = Space.m), verticalAlignment = Alignment.CenterVertically) {
            MemberFace(thread.author)
            Spacer(Modifier.width(Space.m))
            Column(Modifier.weight(1f)) {
                MarkedText(AnnotatedString(thread.title), null, Brief.type.rowTitle, c.ink)
                Spacer(Modifier.height(Space.xxs))
                val subject = when {
                    !showSubject -> null
                    thread.isArticle -> "Story"
                    else -> thread.subjectTitle
                }
                Text(listOfNotNull(subject, thread.name, thread.last.short()).joinToString(" · "), style = Brief.type.meta, color = c.inkMuted)
            }
            if (thread.replies > 0) {
                val spoken = if (thread.replies == 1) "1 reply" else "${thread.replies} replies"
                Row(Modifier.align(Alignment.Top).padding(start = Space.m).semantics(mergeDescendants = true) { contentDescription = spoken },
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.ChatBubbleOutline, null, Modifier.size(Space.gutter), tint = c.inkMuted)
                    Text("${thread.replies}", style = Brief.type.meta, color = c.inkMuted, modifier = Modifier.padding(start = Space.xs))
                }
            }
        }
        Rule()
    }
}

/** A discussion. For a story nobody has commented on it is an open field and nothing else. */
@Composable
internal fun TalkPage(id: String, storyTitle: String?, state: ForumState, model: ForumActions, doors: Doors,
                      openSubject: (String) -> Unit) {
    val c = Brief.colors
    LaunchedEffect(id) { model.loadTalk(id) }
    val loaded = state.talks[id]
    val talk = loaded?.value
    val posts = talk?.let(state::visiblePosts).orEmpty()
    val list = rememberLazyListState()
    Column(Modifier.fillMaxSize().background(c.paper).imePadding()) {
        PageBar(doors.back, Modifier.column())
        LazyColumn(Modifier.weight(1f), list, PaddingValues(bottom = Space.xl)) {
            item("title") {
                Column(Modifier.column().padding(horizontal = Space.l).padding(top = Space.s, bottom = Space.s)) {
                    Text(talk?.thread?.title ?: storyTitle ?: "", style = Brief.type.headline, color = c.ink,
                        modifier = Modifier.semantics { heading() })
                    val subject = talk?.thread?.subject ?: id.takeIf { it.startsWith("article:") }
                    if (subject != null) TextAction(if (subject.startsWith("article:")) "Read the story"
                        else "About ${talk?.thread?.subjectTitle.orEmpty()}") { openSubject(subject) }
                }
            }
            items(posts, key = { it.id }) { post ->
                PostRow(post, onReport = { model.report(post, it) }, onHide = { model.hide(post.author) }, onDelete = { model.delete(post, id) })
            }
            if (posts.isEmpty()) item("empty") {
                when {
                    loaded == null || loaded.loading -> Note("Opening…")
                    loaded.failed -> Column(Modifier.column()) {
                        Note("Couldn't reach the forum.")
                        TextAction("Try again", Modifier.padding(horizontal = Space.l)) { model.loadTalk(id) }
                    }
                    id.startsWith("article:") -> Note("No comments yet. Yours starts the discussion.")
                    else -> Note("This discussion is gone.")
                }
            }
        }
        if (talk != null || (id.startsWith("article:") && loaded?.loading == false && !loaded.failed)) {
            Answer(if (talk == null) "Write the first comment" else "Write a reply", state) { text, name, done ->
                model.answer(talk?.thread?.takeIf { !it.isArticle }?.id ?: id, storyTitle, text, name, done)
            }
        }
    }
    // After your own reply arrives, show it.
    val count = posts.size
    LaunchedEffect(count) { if (posts.lastOrNull()?.mine == true && count > 1) list.animateScrollToItem(count) }
}

@Composable
private fun PostRow(post: ForumPost, onReport: (ReportReason) -> Unit, onHide: () -> Unit, onDelete: () -> Unit) {
    val c = Brief.colors
    var menu by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    Column(Modifier.column().padding(horizontal = Space.l)) {
        Row(Modifier.fillMaxWidth().padding(top = Space.m), verticalAlignment = Alignment.CenterVertically) {
            MemberFace(post.author, Space.xxl)
            Text(post.name, style = Brief.type.button, color = c.ink, modifier = Modifier.padding(start = Space.s))
            Text(" · " + post.created.short(), style = Brief.type.meta, color = c.inkMuted, modifier = Modifier.weight(1f))
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreHoriz, "More about this post by ${post.name}", tint = c.inkMuted) }
                DropdownMenu(menu, { menu = false; reporting = false }, containerColor = c.card) {
                    @Composable fun option(label: String, action: () -> Unit) =
                        DropdownMenuItem(text = { Text(label, style = Brief.type.deck, color = c.ink) }, onClick = action)
                    when {
                        reporting -> ReportReason.entries.forEach { reason -> option(reason.label) { menu = false; reporting = false; onReport(reason) } }
                        post.mine -> option("Delete") { menu = false; onDelete() }
                        else -> {
                            option("Report") { reporting = true }
                            option("Hide ${post.name}") { menu = false; onHide() }
                        }
                    }
                }
            }
        }
        SelectionContainer { Text(post.body, style = Brief.type.deck, color = c.ink, modifier = Modifier.padding(bottom = Space.gutter)) }
        Rule()
    }
}

/** The field at the bottom. The first time somebody writes, it asks what to call them before it sends. */
@Composable
private fun Answer(hint: String, state: ForumState, send: (String, String, () -> Unit) -> Unit) {
    val c = Brief.colors
    val keyboard = LocalSoftwareKeyboardController.current
    var text by rememberSaveable { mutableStateOf("") }
    var naming by rememberSaveable { mutableStateOf(false) }
    fun post(name: String) = send(text.trim(), name) { text = ""; naming = false; keyboard?.hide() }
    Column(Modifier.background(c.paper)) {
        Rule()
        Row(Modifier.column().padding(start = Space.l, end = Space.s, top = Space.s, bottom = Space.s), verticalAlignment = Alignment.Bottom) {
            OutlinedTextField(text, { text = it.take(BODY_MAX) }, Modifier.weight(1f), textStyle = Brief.type.deck, shape = BriefShapes.button,
                placeholder = { Text(hint, style = Brief.type.deck) }, maxLines = 6,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
            SendButton(text.isNotBlank(), state.sending) { state.name?.let(::post) ?: run { naming = true } }
        }
    }
    if (naming) NameDialog(state.sending, { naming = false }, ::post)
}

@Composable
private fun SendButton(ready: Boolean, sending: Boolean, onClick: () -> Unit) {
    val c = Brief.colors
    IconButton(onClick = onClick, enabled = ready && !sending, modifier = Modifier.padding(bottom = Space.xs)) {
        if (sending) CircularProgressIndicator(Modifier.size(Space.l), color = c.ink, strokeWidth = Space.xxs)
        else Icon(Icons.AutoMirrored.Outlined.Send, "Send", tint = if (ready) c.ink else c.inkMuted)
    }
}

internal const val HOUSE_RULES = "Be kind and stay on the subject. No hate, threats, spam, private information or illegal content. " +
    "Posts that break this are removed, and so are people who keep doing it."

/** Asked once. There is no account, no email and no password. A dialog, because it stays above the keyboard. */
@Composable
private fun NameDialog(sending: Boolean, onClose: () -> Unit, onDone: (String) -> Unit) {
    val c = Brief.colors
    val focus = remember { FocusRequester() }
    var name by rememberSaveable { mutableStateOf("") }
    val ready = name.trim().length >= 2 && !sending
    AlertDialog(onDismissRequest = onClose, containerColor = c.card,
        title = { Text("What should we call you?", style = Brief.type.headlineSmall, color = c.ink) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it.take(NAME_MAX) }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
                    shape = BriefShapes.button, textStyle = Brief.type.deck,
                    placeholder = { Text("A name others will see", style = Brief.type.deck) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done))
                Text(HOUSE_RULES, style = Brief.type.meta, color = c.inkMuted, modifier = Modifier.padding(top = Space.m))
            }
        },
        confirmButton = {
            TextButton(onClick = { onDone(name.trim()) }, enabled = ready) {
                Text("Agree and post", style = Brief.type.button, color = if (ready) c.ink else c.inkMuted)
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel", style = Brief.type.button, color = c.inkMuted) } })
    LaunchedEffect(Unit) { focus.requestFocus() }
}

/** A new discussion, about a directory entry or about anything at all. */
@Composable
internal fun ComposePage(subject: String?, subjectTitle: String?, state: ForumState, model: ForumActions, doors: Doors, opened: (String) -> Unit) {
    val c = Brief.colors
    var title by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var naming by rememberSaveable { mutableStateOf(false) }
    val ready = title.trim().length >= 4 && body.isNotBlank()
    fun post(name: String) = model.start(title.trim(), body.trim(), subject?.let { "entity:$it" }, subjectTitle, name) {
        naming = false
        opened(it.thread.id)
    }
    Column(Modifier.fillMaxSize().background(c.paper).imePadding()) {
        PageBar(doors.back, Modifier.column()) { SendButton(ready, state.sending) { state.name?.let(::post) ?: run { naming = true } } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).column().padding(horizontal = Space.l)) {
            Text(if (subjectTitle == null) "Start a discussion" else "Discuss $subjectTitle", style = Brief.type.headline, color = c.ink,
                modifier = Modifier.padding(vertical = Space.s).semantics { heading() })
            OutlinedTextField(title, { title = it.take(TITLE_MAX).replace("\n", " ") }, Modifier.fillMaxWidth(), shape = BriefShapes.button,
                textStyle = Brief.type.rowTitle, placeholder = { Text("What is it about?", style = Brief.type.deck) }, maxLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
            Spacer(Modifier.height(Space.m))
            OutlinedTextField(body, { body = it.take(BODY_MAX) }, Modifier.fillMaxWidth(), shape = BriefShapes.button,
                textStyle = Brief.type.deck, placeholder = { Text("Tell us more", style = Brief.type.deck) }, minLines = 6,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
            Spacer(Modifier.height(Space.xl))
        }
    }
    if (naming) NameDialog(state.sending, { naming = false }, ::post)
}
