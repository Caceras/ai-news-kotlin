package com.caceras.aibrief.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import com.caceras.aibrief.ui.theme.Brief
import com.caceras.aibrief.ui.theme.BriefShapes
import com.caceras.aibrief.ui.theme.Measure
import com.caceras.aibrief.ui.theme.Space

/** The narrow column every list and page is centred in on a wide screen. */
fun Modifier.column(): Modifier = fillMaxWidth().wrapContentWidth().widthIn(max = Measure.text).fillMaxWidth()

/** A tab's name at the top, with at most one or two actions. */
@Composable
fun TabHeader(title: String, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.column().heightIn(min = Space.touch + Space.gutter).padding(start = Space.l, end = Space.s),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = Brief.type.pageTitle, color = Brief.colors.ink,
            modifier = Modifier.weight(1f).semantics { heading() })
        actions()
    }
}

/** Back, and whatever the page itself needs. */
@Composable
fun PageBar(onBack: () -> Unit, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = Space.xs, end = Space.s), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Brief.colors.ink) }
        Spacer(Modifier.weight(1f))
        actions()
    }
}

/** Words side by side with a line under the chosen one. Scrolls sideways when they do not fit. */
@Composable
fun <T> TabStrip(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    val c = Brief.colors
    Column(Modifier.column()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.m).selectableGroup()) {
            options.forEach { option ->
                val chosen = option == selected
                Box(Modifier.selectable(chosen, role = Role.Tab) { onSelect(option) }.heightIn(min = Space.touch)
                    .padding(horizontal = Space.s).drawBehind {
                        val line = Space.xxs.toPx()
                        if (chosen) drawRect(c.brandInk, Offset(0f, size.height - line), Size(size.width, line))
                    }, contentAlignment = Alignment.Center) {
                    Text(label(option), style = Brief.type.button, color = if (chosen) c.brandInk else c.inkMuted, maxLines = 1)
                }
            }
        }
        Rule()
    }
}

/** An open search field, always in the same place under the tabs. */
@Composable
fun SearchField(query: String, label: String, onChange: (String) -> Unit) {
    val c = Brief.colors
    val keyboard = LocalSoftwareKeyboardController.current
    BasicTextField(query, onChange, singleLine = true, textStyle = Brief.type.deck.copy(color = c.ink), cursorBrush = SolidColor(c.ink),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        modifier = Modifier.column().padding(horizontal = Space.l, vertical = Space.m).semantics { contentDescription = label },
        decorationBox = { field ->
            Row(Modifier.fillMaxWidth().background(c.field, BriefShapes.button).border(Space.hairline, c.rule, BriefShapes.button)
                .heightIn(min = Space.touch).padding(start = Space.m), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Search, null, tint = c.inkMuted)
                Spacer(Modifier.width(Space.s))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(label, style = Brief.type.deck, color = c.inkMuted, modifier = Modifier.clearAndSetSemantics { })
                    field()
                }
                if (query.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Outlined.Close, "Clear search", tint = c.inkMuted) }
            }
        })
}

/** The one main thing a tab lets you do, such as starting a thread. */
@Composable
fun MainButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Brief.colors
    Row(modifier.minimumInteractiveComponentSize().clip(BriefShapes.button).background(c.brand).clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = Space.m, vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Add, null, tint = c.onBrand)
        Spacer(Modifier.width(Space.xs))
        Text(label, style = Brief.type.button, color = c.onBrand, maxLines = 1)
    }
}

/** A choice shown as its current value. Tapping it lists the others. */
@Composable
fun <T> Picker(options: List<T>, selected: T, label: (T) -> String, purpose: String, onSelect: (T) -> Unit) {
    val c = Brief.colors
    var open by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.minimumInteractiveComponentSize().clickable(role = Role.DropdownList, onClickLabel = purpose) { open = true }
            .semantics(mergeDescendants = true) { contentDescription = purpose },
            verticalAlignment = Alignment.CenterVertically) {
            Text(label(selected), style = Brief.type.button, color = c.ink, maxLines = 1)
            Icon(Icons.Outlined.ExpandMore, null, tint = c.inkMuted)
        }
        DropdownMenu(open, { open = false }, containerColor = c.card) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(label(option), style = Brief.type.deck, color = c.ink) },
                    trailingIcon = { if (option == selected) Icon(Icons.Outlined.Check, "Selected", tint = c.ink) },
                    onClick = { open = false; onSelect(option) })
            }
        }
    }
}

/** The row used for everything that has a page: a mark, a name, a few words and at most one figure. */
@Composable
internal fun EntryRow(
    name: String,
    detail: String,
    onClick: () -> Unit,
    mark: @Composable () -> Unit,
    rank: Int? = null,
    value: String? = null,
    /** Zero to one, drawn as a bar under the name. */
    bar: Float? = null,
    /** The small logo of the maker, before the words under the name. */
    detailMark: (@Composable () -> Unit)? = null,
) {
    val c = Brief.colors
    Column(Modifier.column().clickable(role = Role.Button, onClick = onClick).padding(horizontal = Space.l)) {
        Row(Modifier.fillMaxWidth().padding(vertical = Space.m), verticalAlignment = Alignment.CenterVertically) {
            if (rank != null) Text("$rank", style = Brief.type.meta, color = c.inkMuted, modifier = Modifier.widthIn(min = Space.xl))
            mark()
            Spacer(Modifier.width(Space.m))
            Column(Modifier.weight(1f)) {
                Text(name, style = Brief.type.rowTitle, color = c.ink)
                if (detail.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                    if (detailMark != null) { detailMark(); Spacer(Modifier.width(Space.xs)) }
                    Text(detail, style = Brief.type.meta, color = c.inkMuted)
                }
                if (bar != null) {
                    Spacer(Modifier.height(Space.s))
                    Box(Modifier.fillMaxWidth().height(Space.s).background(c.rule, BriefShapes.thumb)) {
                        Box(Modifier.fillMaxWidth(bar.coerceIn(0f, 1f)).height(Space.s).background(c.bar, BriefShapes.thumb))
                    }
                }
            }
            if (value != null) Text(value, style = Brief.type.rowTitle, color = c.ink,
                modifier = Modifier.padding(start = Space.m))
        }
        Rule()
    }
}

/** A heading between the parts of a page. */
@Composable
fun PartHeading(text: String, modifier: Modifier = Modifier) {
    Text(text, style = Brief.type.headlineSmall, color = Brief.colors.ink,
        modifier = modifier.column().padding(start = Space.l, end = Space.l, top = Space.xxl, bottom = Space.xs).semantics { heading() })
}

/** One quiet sentence where a list would have been. */
@Composable
fun Note(text: String, modifier: Modifier = Modifier) {
    Text(text, style = Brief.type.deck, color = Brief.colors.inkMuted,
        modifier = modifier.column().padding(horizontal = Space.l, vertical = Space.gutter))
}

/** A plain text action, for the one thing a part of the page offers. */
@Composable
fun TextAction(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(label, style = Brief.type.button, color = Brief.colors.ink,
        modifier = modifier.minimumInteractiveComponentSize().clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = Space.s))
}

/** A fact and its value on one line, or stacked when the text is large. */
@Composable
fun FactRow(label: String, value: String) {
    val c = Brief.colors
    Column(Modifier.column().padding(horizontal = Space.l)) {
        Row(Modifier.fillMaxWidth().padding(vertical = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.gutter)) {
            Text(label, style = Brief.type.deck, color = c.inkMuted, modifier = Modifier.weight(1f).alignByBaseline())
            Text(value, style = Brief.type.deck, color = c.ink, textAlign = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier.weight(1.5f).alignByBaseline())
        }
        Rule()
    }
}
