package com.caceras.aibrief

import com.caceras.aibrief.data.EditionExtras
import com.caceras.aibrief.data.EntityKind
import com.caceras.aibrief.data.OwnerPosts
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reads the edition that is about to go live, so a broken directory stops the build. */
class DirectoryIndexTest {
    private val raw = File("../content/posts.json").readText()
    private val index = DirectoryIndex(EditionExtras.parse(raw))

    @Test fun everyKindHasEntriesAndEveryLinkLeadsSomewhere() {
        EntityKind.entries.forEach { kind -> assertTrue("No $kind", index.entities.count { it.kind == kind } >= 5) }
        index.entities.forEach { entity ->
            assertTrue("${entity.id} says nothing", entity.about.isNotBlank())
            entity.related.forEach { assertNotNull("${entity.id} links to missing $it", index.entity(it)) }
        }
    }

    @Test fun everyWriterHasASquarePortrait() {
        assertTrue(index.authors.size >= 4)
        index.authors.forEach { author -> assertTrue(author.portrait.rows.all { it.size == author.portrait.rows.size }) }
    }

    @Test fun everyStoryNamesAKnownWriterAndKnownEntries() {
        OwnerPosts.parse(raw).forEach { post ->
            post.authorId?.let { assertNotNull("${post.id} by $it", index.author(it)) }
            post.entities.forEach { assertTrue("${post.id} links to missing $it", it.startsWith("model/") || index.nameOf(it) != null) }
        }
    }

    @Test fun rankingsAreOrderedTheRightWayRound() {
        val best = index.ranked(Modality.TEXT, RankBy.SCORE).mapNotNull { it.measure(RankBy.SCORE) }
        assertTrue(best.size >= 20)
        assertEquals(best.sortedDescending(), best)
        val cheap = index.ranked(Modality.TEXT, RankBy.COST).mapNotNull { it.measure(RankBy.COST) }
        assertEquals(cheap.sorted(), cheap)
        val value = index.ranked(Modality.TEXT, RankBy.VALUE).first()
        assertEquals(value.row!!.score!! / value.row!!.cost!!, value.measure(RankBy.VALUE)!!, 1e-9)
        assertTrue(index.ranked(Modality.TEXT, RankBy.POPULAR).size >= 10)
    }

    @Test fun ourScoreStaysOnAScaleOfTen() {
        index.models.mapNotNull { it.measure(RankBy.OURS) }.forEach { assertTrue("$it", it in 0.0..10.0) }
    }

    @Test fun orderingsWithoutFiguresAreNotOffered() {
        Modality.entries.forEach { modality ->
            index.ordersFor(modality).forEach { by -> assertTrue("$modality $by", index.ranked(modality, by).isNotEmpty()) }
        }
        assertTrue(RankBy.TIME !in index.ordersFor(Modality.IMAGE))
    }

    @Test fun relationsReadBothWays() {
        val person = index.entity("sam-altman")!!
        assertTrue("openai" in person.related)
        assertTrue(index.related("openai").any { it.id == "sam-altman" })
    }

    @Test fun modelsFindTheirMaker() {
        val openai = index.entity("openai")!!
        assertTrue(index.modelsBy(openai).isNotEmpty())
        assertTrue(index.modelsBy(openai).all { index.makerOf(it) == openai })
    }

    @Test fun searchFindsEntriesAndModels() {
        val (entries, models) = index.search("openai")
        assertEquals("openai", entries.first().id)
        assertTrue(models.isNotEmpty())
        assertTrue(index.search("zzzz").first.isEmpty())
    }

    @Test fun equalFiguresShareAPlace() = assertEquals(listOf(1, 2, 3, 4, 4, 6), sharedPlaces(listOf("65", "62", "61", "59", "59", "55")))

    @Test fun everyLogoInTheDirectoryIsBundled() = index.entities.mapNotNull { it.logo }.distinct().forEach {
        assertTrue("No logo file for $it", File("../content/media/logos/$it.png").exists() || File("../content/media/logos/$it.jpg").exists())
    }

    @Test fun toolsAndPeopleKnowTheirCompany() {
        assertEquals("openai", index.companyOf(index.entity("chatgpt")!!)?.id)
        assertEquals("anthropic", index.companyOf(index.entity("dario-amodei")!!)?.id)
    }
}
