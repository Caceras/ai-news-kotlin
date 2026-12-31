package com.caceras.aibrief.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import com.caceras.aibrief.data.PixelArt
import com.caceras.aibrief.ui.theme.Brief
import com.caceras.aibrief.ui.theme.BriefShapes
import com.caceras.aibrief.ui.theme.Faces
import com.caceras.aibrief.ui.theme.Measure
import com.caceras.aibrief.ui.theme.Space
import kotlin.math.floor

private const val LOGOS = "https://raw.githubusercontent.com/Caceras/ai-news-kotlin/main/content/media/logos/"

/** The address of a bundled logo. The app reads it from its own files and only then from the network. */
internal fun logoUrl(name: String) = LOGOS + name + if (name == "primeintellect") ".jpg" else ".png"

/** A maker's logo on its white tile, or the first letters of the name when there is no logo. Decoration only. */
@Composable
internal fun LogoMark(logo: String?, name: String, side: Dp = Measure.mark, round: Boolean = false) {
    val shape = if (round) BriefShapes.round else BriefShapes.button
    if (logo == null) {
        Box(Modifier.size(side).background(Brief.colors.placeholder, shape).clearAndSetSemantics { },
            contentAlignment = Alignment.Center) {
            Text(initials(name), style = if (side > Measure.mark) Brief.type.headline else Brief.type.button, color = Brief.colors.ink)
        }
    } else Box(Modifier.size(side).clip(shape).background(Brief.colors.onImage)
        .padding(if (side < Measure.mark) Space.hairline else Space.xs), contentAlignment = Alignment.Center) {
        AsyncArticleImage(logoUrl(logo), null, Modifier.fillMaxSize(), aspectRatio = null, fit = true, fixedSide = side)
    }
}

/** A person: initials on a colour of their own. We hold no licensed portraits and never draw a real face. */
@Composable
internal fun PersonMark(name: String, side: Dp = Measure.mark) {
    Box(Modifier.size(side).background(Faces.backgrounds[Math.floorMod(name.hashCode(), Faces.backgrounds.size)], BriefShapes.round)
        .clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        Text(initials(name), style = if (side > Measure.mark) Brief.type.headline else Brief.type.button, color = Faces.initials)
    }
}

/** An idea has no logo, so it gets a plain line icon. */
@Composable
internal fun IconMark(icon: ImageVector, side: Dp = Measure.mark) {
    Box(Modifier.size(side).background(Brief.colors.field, BriefShapes.button), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(side * 0.6f), tint = Brief.colors.inkMuted)
    }
}

/** "Fei-Fei Li" is FL, "RAG" is RA and "World model" is WM. */
internal fun initials(name: String): String {
    val words = name.split(' ').filter { it.firstOrNull()?.isLetterOrDigit() == true }
    return (if (words.size > 1) "${words.first().first()}${words.last().first()}" else name.filter { it.isLetterOrDigit() }.take(2)).uppercase()
}

/** Draws a grid of colours without gaps or blurred edges, whatever the size. */
private fun Modifier.pixels(rows: List<List<Color?>>, inset: Float) = drawBehind {
    val count = rows.size.coerceAtLeast(1)
    val cell = floor(size.width * (1 - 2 * inset) / count)
    if (cell < 1f) return@drawBehind
    val left = floor((size.width - cell * count) / 2)
    val top = floor((size.height - cell * count) / 2)
    rows.forEachIndexed { y, row ->
        row.forEachIndexed { x, colour ->
            if (colour != null) drawRect(colour, Offset(left + x * cell, top + y * cell), Size(cell, cell))
        }
    }
}

/** One of our AI writers. */
@Composable
internal fun PixelPortrait(art: PixelArt, side: Dp = Measure.mark) {
    val rows = remember(art) { art.rows.map { row -> row.map { value -> value?.let { Color(it) } } } }
    Box(Modifier.size(side).background(Color(art.background), BriefShapes.round).pixels(rows, inset = 0.14f))
}

/** A forum member's face: the same person always gets the same one, and nobody has to upload a picture. */
@Composable
internal fun MemberFace(author: String, side: Dp = Measure.mark) {
    val face = remember(author) { memberFace(author) }
    Box(Modifier.size(side).background(face.first, BriefShapes.round).pixels(face.second, inset = 0.2f))
}

/** An eight by eight creature, mirrored left to right, with two eyes. */
internal fun memberFace(author: String): Pair<Color, List<List<Color?>>> {
    var seed = author.fold(1125899906842597L) { hash, char -> 31 * hash + char.code }
    fun next(bound: Int): Int {
        // SplitMix64: small, and the same on every phone.
        seed += -7046029254386353131L
        var z = seed
        z = (z xor (z ushr 30)) * -4658895280553007687L
        z = (z xor (z ushr 27)) * -7723592293110705685L
        return Math.floorMod(z xor (z ushr 31), bound.toLong()).toInt()
    }
    val background = Faces.backgrounds[next(Faces.backgrounds.size)]
    val figure = Faces.figures[next(Faces.figures.size)]
    val half = List(8) { y ->
        List(4) { x ->
            val chance = when {
                y in 2..5 && x >= 1 -> 100
                y == 6 && x >= 2 -> 90
                else -> 45
            }
            if (next(100) < chance) figure else null
        }.toMutableList()
    }
    half[3][2] = Faces.eye
    return background to half.map { it + it.reversed() }
}
