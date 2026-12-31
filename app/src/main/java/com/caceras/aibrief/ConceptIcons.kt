package com.caceras.aibrief

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Functions
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Leaderboard
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.ScatterPlot
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.Work
import androidx.compose.ui.graphics.vector.ImageVector

/** A line icon for each idea in the directory. A new idea gets the light bulb until it has one of its own. */
internal fun conceptIcon(id: String): ImageVector = when (id) {
    "model-weights" -> Icons.Outlined.Memory
    "open-weights" -> Icons.Outlined.LockOpen
    "distillation" -> Icons.Outlined.Science
    "world-model" -> Icons.Outlined.Public
    "token" -> Icons.Outlined.DataObject
    "context-window" -> Icons.Outlined.Straighten
    "rag" -> Icons.AutoMirrored.Outlined.MenuBook
    "ai-agent" -> Icons.Outlined.SmartToy
    "fine-tuning" -> Icons.Outlined.Tune
    "inference" -> Icons.Outlined.Bolt
    "transformer" -> Icons.Outlined.Hub
    "quantisation" -> Icons.Outlined.Compress
    "mixture-of-experts" -> Icons.Outlined.Groups
    "multimodal" -> Icons.Outlined.Layers
    "hallucination" -> Icons.Outlined.Psychology
    "prompt-injection" -> Icons.Outlined.BugReport
    "jailbreak" -> Icons.Outlined.Key
    "benchmark" -> Icons.Outlined.Speed
    "intelligence-index" -> Icons.Outlined.Leaderboard
    "embeddings" -> Icons.Outlined.ScatterPlot
    "vibe-coding" -> Icons.Outlined.Code
    "training-data" -> Icons.Outlined.Storage
    "device-fingerprinting" -> Icons.Outlined.Fingerprint
    "lean" -> Icons.AutoMirrored.Outlined.FactCheck
    "langlands-program" -> Icons.Outlined.Functions
    "neocloud" -> Icons.Outlined.Cloud
    "ai-and-jobs" -> Icons.Outlined.Work
    "deepfake" -> Icons.Outlined.Face
    "content-credentials" -> Icons.Outlined.Verified
    else -> Icons.Outlined.Lightbulb
}
