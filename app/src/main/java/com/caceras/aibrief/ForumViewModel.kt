package com.caceras.aibrief

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.caceras.aibrief.data.ForumPost
import com.caceras.aibrief.data.ForumRefused
import com.caceras.aibrief.data.ForumRepository
import com.caceras.aibrief.data.ForumSort
import com.caceras.aibrief.data.ForumTalk
import com.caceras.aibrief.data.ForumThread
import com.caceras.aibrief.data.ReportReason
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Something fetched: still on its way, here, or out of reach. A copy already on screen stays while a new one loads. */
internal data class Loaded<T>(val value: T? = null, val loading: Boolean = false, val failed: Boolean = false)

internal data class ForumState(
    val name: String? = null,
    val hidden: Set<String> = emptySet(),
    val lists: Map<ForumSort, Loaded<List<ForumThread>>> = emptyMap(),
    /** Discussions by thread id, or by `article:<id>`. A loaded null means nobody has commented yet. */
    val talks: Map<String, Loaded<ForumTalk>> = emptyMap(),
    /** Discussions about a directory entry. */
    val about: Map<String, Loaded<List<ForumThread>>> = emptyMap(),
    val sending: Boolean = false,
) {
    fun visible(threads: List<ForumThread>): List<ForumThread> = threads.filter { it.author !in hidden }
    fun visiblePosts(talk: ForumTalk): List<ForumPost> = talk.posts.filter { it.author !in hidden }

    /** Puts a fresh discussion everywhere it is shown, so a list and a page never disagree. */
    fun with(talk: ForumTalk): ForumState {
        val fresh = Loaded(talk)
        val keys = listOfNotNull(talk.thread.id, talk.thread.subject?.takeIf { talk.thread.isArticle })
        return copy(talks = talks + keys.associateWith { fresh })
    }
}

/** What a discussion can ask for. The view model answers; snapshots and tests can stand in for it. */
internal interface ForumActions {
    fun loadTalk(id: String) = Unit
    fun start(title: String, body: String, subject: String?, subjectTitle: String?, name: String, done: (ForumTalk) -> Unit) = Unit
    fun answer(talkId: String, storyTitle: String?, body: String, name: String, done: () -> Unit) = Unit
    fun report(post: ForumPost, reason: ReportReason) = Unit
    fun hide(author: String) = Unit
    fun delete(post: ForumPost, talkId: String) = Unit
}

internal class ForumViewModel(application: Application) : AndroidViewModel(application), ForumActions {
    private val repository = ForumRepository(application)
    private val _state = MutableStateFlow(ForumState())
    val state = _state.asStateFlow()
    private val _notices = Channel<String>(Channel.CONFLATED)
    val notices = _notices.receiveAsFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val name = repository.savedName()
            val hidden = repository.hiddenAuthors()
            _state.update { it.copy(name = name ?: it.name, hidden = hidden + it.hidden) }
        }
    }

    fun loadList(sort: ForumSort) = load({ lists[sort] }, { copy(lists = lists + (sort to it)) }) { repository.threads(sort) }
    fun loadAbout(subject: String) = load({ about[subject] }, { copy(about = about + (subject to it)) }) { repository.about(subject) }
    override fun loadTalk(id: String) = load({ talks[id] }, { copy(talks = talks + (id to it)) }) { repository.talk(id) }

    private fun <T> load(current: ForumState.() -> Loaded<T>?, put: ForumState.(Loaded<T>) -> ForumState, fetch: () -> T?) {
        val before = _state.value.current()
        if (before?.loading == true) return
        _state.update { it.put(Loaded(before?.value, loading = true)) }
        viewModelScope.launch {
            val result = try {
                Loaded(withContext(Dispatchers.IO) { fetch() })
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                Loaded(_state.value.current()?.value, failed = true)
            }
            _state.update { it.put(result) }
        }
    }

    /** Sends something and hands the finished discussion to [done]. The text stays in the field if it fails. */
    private fun send(name: String, work: () -> ForumTalk, done: (ForumTalk) -> Unit) {
        if (_state.value.sending) return
        _state.update { it.copy(sending = true) }
        viewModelScope.launch {
            try {
                val talk = withContext(Dispatchers.IO) { work() }
                _state.update { it.with(talk).copy(name = name) }
                done(talk)
                _state.value.lists.keys.forEach(::loadList)
                talk.thread.subject?.takeIf { it in _state.value.about }?.let(::loadAbout)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _notices.trySend(reason(error))
            } finally {
                _state.update { it.copy(sending = false) }
            }
        }
    }

    override fun start(title: String, body: String, subject: String?, subjectTitle: String?, name: String, done: (ForumTalk) -> Unit) =
        send(name, { repository.start(title, body, subject, subjectTitle, name) }, done)

    /** Comments on a story or replies in a discussion. The first comment on a story opens its discussion. */
    override fun answer(talkId: String, storyTitle: String?, body: String, name: String, done: () -> Unit) = send(name, {
        if (talkId.startsWith("article:")) repository.comment(talkId, storyTitle ?: "Story", body, name)
        else repository.reply(talkId, body, name)
    }) { done() }

    override fun report(post: ForumPost, reason: ReportReason) = quietly("Thank you. We will look at it.") { repository.report(post.id, reason) }

    override fun hide(author: String) {
        _state.update { it.copy(hidden = it.hidden + author) }
        quietly("You will not see this person any more.") { repository.saveHidden(_state.value.hidden) }
    }

    fun showEveryone() {
        _state.update { it.copy(hidden = emptySet()) }
        quietly("Hidden people are visible again.") { repository.saveHidden(emptySet()) }
    }

    override fun delete(post: ForumPost, talkId: String) = quietly("Deleted.", { loadTalk(talkId); _state.value.lists.keys.forEach(::loadList) }) {
        repository.deletePost(post.id)
    }

    fun deleteEverything() = quietly("Everything you wrote in the forum is deleted.", {
        _state.update { ForumState(hidden = it.hidden) }
    }) { repository.deleteEverything() }

    private fun quietly(success: String, after: () -> Unit = {}, work: () -> Unit) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { work() }
                after()
                _notices.trySend(success)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _notices.trySend(reason(error))
            }
        }
    }

    private fun reason(error: Exception) =
        if (error is ForumRefused) error.message.orEmpty() else "Couldn't reach the forum. Check your connection and try again."
}
