package com.caceras.aibrief

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.caceras.aibrief.data.ForumPost
import com.caceras.aibrief.data.NewsArticle
import com.caceras.aibrief.ui.components.MemberFace
import com.caceras.aibrief.ui.components.PartHeading
import com.caceras.aibrief.ui.components.Rule
import com.caceras.aibrief.ui.components.TextAction
import com.caceras.aibrief.ui.components.column
import com.caceras.aibrief.ui.components.scaledLines
import com.caceras.aibrief.ui.theme.Brief
import com.caceras.aibrief.ui.theme.Space

/** The forum subject of a story. Stories read from the edition carry a `post-` prefix that the forum does not need. */
internal val NewsArticle.forumSubject: String get() = "article:" + id.removePrefix("post-")

/** What the story is about, each with a page of its own. */
internal fun LazyListScope.storySubjects(article: NewsArticle, index: DirectoryIndex?, open: (String) -> Unit) {
    if (index == null) return
    val known = article.entities.filter { index.nameOf(it) != null }.take(5)
    if (known.isEmpty()) return
    item("subjects") { PartHeading("In this story") }
    items(known, key = { "subject-$it" }) { id ->
        index.entity(id)?.let { EntityEntry(it, index, open) } ?: index.model(id)?.let { ModelEntry(it, null, null, null, open) }
    }
}

/** The latest comments on a story, or an invitation to write the first. */
internal fun LazyListScope.storyDiscussion(posts: List<ForumPost>, open: () -> Unit) {
    item("discussion") { PartHeading("Comments") }
    items(posts.takeLast(2), key = { "comment-" + it.id }) { post ->
        val c = Brief.colors
        Column(Modifier.column().clickable(role = Role.Button, onClickLabel = "Open the discussion", onClick = open).padding(horizontal = Space.l)) {
            Row(Modifier.fillMaxWidth().padding(vertical = Space.m)) {
                MemberFace(post.author, Space.xxl)
                Column(Modifier.padding(start = Space.m)) {
                    Text(post.name, style = Brief.type.button, color = c.ink)
                    Text(post.body, style = Brief.type.deck, color = c.ink, maxLines = scaledLines(4), overflow = TextOverflow.Ellipsis)
                }
            }
            Rule()
        }
    }
    item("discuss") {
        TextAction(when {
            posts.isEmpty() -> "Write the first comment"
            posts.size <= 2 -> "Join the discussion"
            else -> "Read all ${posts.size} comments"
        }, Modifier.column().padding(horizontal = Space.l), open)
    }
}
