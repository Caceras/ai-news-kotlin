package com.caceras.aibrief

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver

/** A page opened on top of a tab. */
internal sealed interface Route {
    val key: String

    data class Story(val id: String) : Route { override val key get() = "story|$id" }
    /** A directory entry or, when the id starts with `model/`, a model. */
    data class Entry(val id: String) : Route { override val key get() = "entry|$id" }
    data class Writer(val id: String) : Route { override val key get() = "writer|$id" }
    /** A discussion by its id, or by the story it belongs to before anyone has commented. */
    data class Talk(val id: String) : Route { override val key get() = "talk|$id" }
    /** Writing a new discussion, about a directory entry or about anything. */
    data class Compose(val entry: String?) : Route { override val key get() = "compose|${entry.orEmpty()}" }

    companion object {
        fun parse(key: String): Route? {
            val value = key.substringAfter('|', "")
            return when (key.substringBefore('|')) {
                "story" -> value.takeIf { it.isNotEmpty() }?.let(::Story)
                "entry" -> value.takeIf { it.isNotEmpty() }?.let(::Entry)
                "writer" -> value.takeIf { it.isNotEmpty() }?.let(::Writer)
                "talk" -> value.takeIf { it.isNotEmpty() }?.let(::Talk)
                "compose" -> Compose(value.ifEmpty { null })
                else -> null
            }
        }
    }
}

/** The pages a reader has opened, oldest first. Back always returns to the one before. */
@JvmInline
internal value class RouteStack(val routes: List<Route> = emptyList()) {
    val top: Route? get() = routes.lastOrNull()
    /** Distinguishes the same page opened twice, so each keeps its own scroll position. */
    val topKey: String? get() = top?.let { "${routes.size}|${it.key}" }

    fun push(route: Route): RouteStack = if (route == top) this else RouteStack((routes + route).takeLast(MAX))
    fun pop(): RouteStack = RouteStack(routes.dropLast(1))
    /** Swaps the page on top, for instance a draft for the discussion it became. */
    fun replace(route: Route): RouteStack = RouteStack(routes.dropLast(1) + route)

    companion object {
        private const val MAX = 40
        val Saver: Saver<RouteStack, Any> = listSaver(
            save = { stack -> stack.routes.map { it.key } },
            restore = { keys -> RouteStack(keys.mapNotNull { (it as? String)?.let(Route::parse) }) },
        )
    }
}
