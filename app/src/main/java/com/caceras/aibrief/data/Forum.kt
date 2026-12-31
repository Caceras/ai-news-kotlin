package com.caceras.aibrief.data

import android.content.Context
import androidx.core.content.edit
import com.caceras.aibrief.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.SecureRandom
import java.time.Duration
import java.time.Instant
import java.util.Base64
import org.json.JSONArray
import org.json.JSONObject

/** A discussion as it appears in a list. */
data class ForumThread(
    val id: String,
    val title: String,
    /** `article:<story id>`, `entity:<directory id>` or null for a free subject. */
    val subject: String?,
    val subjectTitle: String?,
    val last: Instant,
    val name: String,
    val author: String,
    val replies: Int,
) {
    val isArticle: Boolean get() = subject?.startsWith("article:") == true
}

data class ForumPost(val id: String, val author: String, val name: String, val body: String, val created: Instant, val mine: Boolean)

data class ForumTalk(val thread: ForumThread, val posts: List<ForumPost>)

enum class ForumSort(val key: String, val label: String) {
    LATEST("latest", "Latest"), POPULAR("popular", "Popular"), OPEN("open", "Unanswered"), MINE("mine", "Yours")
}

enum class ReportReason(val key: String, val label: String) {
    SPAM("spam", "Spam or advertising"), ABUSE("abuse", "Hateful or bullying"),
    ILLEGAL("illegal", "Illegal or dangerous"), OTHER("other", "Something else")
}

/** The server refused, with a sentence that can be shown to the reader as it is. */
class ForumRefused(message: String) : IOException(message)

/** Reads what the forum server sends. Broken entries are skipped, never shown half empty. */
object ForumJson {
    fun threads(raw: String): List<ForumThread> = JSONObject(raw).getJSONArray("threads").items().mapNotNull(::thread)

    /** Null when nobody has commented on that subject yet. */
    fun talk(raw: String): ForumTalk? {
        val json = JSONObject(raw)
        val body = if (json.has("thread")) json.optJSONObject("thread") ?: return null else json
        val thread = thread(body) ?: return null
        return ForumTalk(thread, body.optJSONArray("posts").items().mapNotNull { row ->
            ForumPost(row.text("id") ?: return@mapNotNull null, row.text("author") ?: return@mapNotNull null,
                row.text("name") ?: return@mapNotNull null, row.text("body") ?: return@mapNotNull null,
                Instant.ofEpochMilli(row.optLong("created")), row.optBoolean("mine"))
        })
    }

    private fun thread(row: JSONObject): ForumThread? {
        return ForumThread(
            row.text("id") ?: return null, row.text("title") ?: return null, row.text("subject"), row.text("subjectTitle"),
            Instant.ofEpochMilli(row.optLong("last")), row.text("name") ?: return null, row.text("author") ?: return null,
            row.optInt("replies").coerceAtLeast(0))
    }

    private fun JSONArray?.items(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
    private fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }
}

/** "now", "5 min", "3 h", "2 d", then the date. */
internal fun ago(then: Instant, now: Instant, date: (Instant) -> String): String {
    val minutes = Duration.between(then, now).toMinutes()
    return when {
        minutes < 1 -> "now"
        minutes < 60 -> "$minutes min"
        minutes < 24 * 60 -> "${minutes / 60} h"
        minutes < 7 * 24 * 60 -> "${minutes / (24 * 60)} d"
        else -> date(then)
    }
}

/**
 * Talks to the forum server. There is no account: the phone makes a random key the first time
 * somebody posts, and that key is what lets them delete their own words later. Every function
 * uses the network or the disk, so call them off the main thread.
 */
class ForumRepository(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("ai_brief_forum", Context.MODE_PRIVATE)

    fun savedName(): String? = preferences.getString(NAME, null)
    fun hiddenAuthors(): Set<String> = preferences.getStringSet(HIDDEN, null).orEmpty().toSet()
    fun saveHidden(authors: Set<String>) = preferences.edit { putStringSet(HIDDEN, authors) }

    fun threads(sort: ForumSort): List<ForumThread> = ForumJson.threads(call("GET", "threads?sort=${sort.key}"))
    fun about(subject: String): List<ForumThread> = ForumJson.threads(call("GET", "threads?subject=${encode(subject)}"))
    fun talk(id: String): ForumTalk? = ForumJson.talk(
        call("GET", if (id.startsWith("article:")) "subject?id=${encode(id)}" else "threads/${encode(id)}"))

    fun start(title: String, body: String, subject: String?, subjectTitle: String?, name: String): ForumTalk =
        send("threads", JSONObject().put("title", title).put("body", body).put("name", name)
            .put("subject", subject).put("subjectTitle", subjectTitle), name)

    fun comment(subject: String, title: String, body: String, name: String): ForumTalk =
        send("comments", JSONObject().put("subject", subject).put("subjectTitle", title.take(120)).put("body", body)
            .put("name", name), name)

    fun reply(thread: String, body: String, name: String): ForumTalk =
        send("threads/${encode(thread)}/replies", JSONObject().put("body", body).put("name", name), name)

    fun report(post: String, reason: ReportReason) {
        key(create = true)
        call("POST", "reports", JSONObject().put("post", post).put("reason", reason.key))
    }

    fun deletePost(post: String) { call("DELETE", "posts/${encode(post)}") }

    /** Removes everything this phone has written, then forgets the key and the name. */
    fun deleteEverything() {
        if (key(create = false) != null) call("DELETE", "me")
        preferences.edit { remove(KEY); remove(NAME) }
    }

    private fun send(path: String, body: JSONObject, name: String): ForumTalk {
        key(create = true)
        val talk = ForumJson.talk(call("POST", path, body)) ?: throw IOException("Empty answer")
        preferences.edit { putString(NAME, name) }
        return talk
    }

    private fun key(create: Boolean): String? = preferences.getString(KEY, null) ?: if (!create) null else {
        val bytes = ByteArray(32).also(SecureRandom()::nextBytes)
        Base64.getUrlEncoder().withoutPadding().encodeToString(bytes).also { preferences.edit(commit = true) { putString(KEY, it) } }
    }

    private fun call(method: String, path: String, body: JSONObject? = null): String {
        val connection = URL(SERVER + path).openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = method
            connection.connectTimeout = TIMEOUT
            connection.readTimeout = TIMEOUT
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "AI-Brief-Android/${BuildConfig.VERSION_NAME}")
            key(create = false)?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            if (connection.responseCode !in 200..299) {
                val reason = connection.errorStream?.use { readBoundedText(it, MAX_ANSWER) }
                    ?.let { runCatching { JSONObject(it).optString("error") }.getOrNull() }
                throw if (reason.isNullOrBlank()) IOException("HTTP ${connection.responseCode}") else ForumRefused(reason)
            }
            connection.inputStream.use { readBoundedText(it, MAX_ANSWER) } ?: throw IOException("Answer too long")
        } finally {
            connection.disconnect()
        }
    }

    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")

    private companion object {
        const val SERVER = "https://caceras.com/aibrief/v1/"
        const val TIMEOUT = 8_000
        const val MAX_ANSWER = 3 * 1024 * 1024
        const val KEY = "key"
        const val NAME = "name"
        const val HIDDEN = "hidden_authors"
    }
}
