package com.caceras.aibrief.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.caceras.aibrief.data.StoryFormat
import com.caceras.aibrief.ui.theme.Brief
import com.caceras.aibrief.ui.theme.Space

internal fun StoryFormat.symbol(): ImageVector = when (this) {
    StoryFormat.NEWS -> Icons.Outlined.Newspaper
    StoryFormat.RELEASE -> Icons.Outlined.RocketLaunch
    StoryFormat.COMPANY -> Icons.Outlined.Business
    StoryFormat.RUMOUR -> Icons.Outlined.QuestionAnswer
    StoryFormat.EVALUATION -> Icons.Outlined.Science
    StoryFormat.BENCHMARK -> Icons.Outlined.Leaderboard
    StoryFormat.BREAKING -> Icons.Outlined.Bolt
    StoryFormat.EXPLAINER -> Icons.Outlined.Lightbulb
    StoryFormat.OPINION -> Icons.Outlined.Edit
    StoryFormat.GUIDE -> Icons.AutoMirrored.Outlined.MenuBook
    StoryFormat.SPONSORED -> Icons.Outlined.Campaign
    StoryFormat.REVIEW -> Icons.Outlined.StarOutline
}

/** The adjacent text already names the story format for accessibility. */
@Composable
internal fun StoryLabel(format: StoryFormat, text: String, modifier: Modifier = Modifier) {
    val ink = if (format == StoryFormat.BREAKING) Brief.colors.breakingInk else Brief.colors.inkMuted
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalAlignment = Alignment.CenterVertically) {
        Icon(format.symbol(), contentDescription = null, modifier = Modifier.size(Space.gutter), tint = ink)
        Text(text, style = Brief.type.meta, color = ink)
    }
}
