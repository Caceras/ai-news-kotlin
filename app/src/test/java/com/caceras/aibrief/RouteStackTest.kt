package com.caceras.aibrief

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RouteStackTest {
    @Test fun backReturnsThroughEveryPageInOrder() {
        val stack = RouteStack().push(Route.Story("a")).push(Route.Entry("model/x")).push(Route.Talk("t1"))
        assertEquals(Route.Entry("model/x"), stack.pop().top)
        assertEquals(Route.Story("a"), stack.pop().pop().top)
        assertNull(stack.pop().pop().pop().pop().top)
    }

    @Test fun openingTheSamePageTwiceInARowDoesNothingButLaterVisitsAreSeparate() {
        val once = RouteStack().push(Route.Entry("openai"))
        assertEquals(once, once.push(Route.Entry("openai")))
        val again = once.push(Route.Entry("sam-altman")).push(Route.Entry("openai"))
        assertNotEquals(once.topKey, again.topKey)
    }

    @Test fun aDraftBecomesTheDiscussionItStarted() {
        val stack = RouteStack().push(Route.Entry("openai")).push(Route.Compose("openai")).replace(Route.Talk("t9"))
        assertEquals(listOf(Route.Entry("openai"), Route.Talk("t9")), stack.routes)
    }

    @Test fun everyPageSurvivesBeingWrittenDown() {
        listOf(Route.Story("post-1"), Route.Entry("model/gpt-6.3"), Route.Writer("quill"), Route.Talk("article:2026-x"),
            Route.Compose(null), Route.Compose("openai")).forEach { assertEquals(it, Route.parse(it.key)) }
        assertNull(Route.parse("story|"))
        assertNull(Route.parse("nonsense"))
    }

    @Test fun aVeryLongTrailIsTrimmedFromTheStart() {
        val stack = (1..60).fold(RouteStack()) { s, i -> s.push(Route.Story("$i")) }
        assertEquals(Route.Story("60"), stack.top)
        assertEquals(40, stack.routes.size)
    }
}
