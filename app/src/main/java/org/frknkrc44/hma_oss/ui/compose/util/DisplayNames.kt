package org.frknkrc44.hma_oss.ui.compose.util

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import org.frknkrc44.hma_oss.ui.util.PresetUtils

/** Human name of a smart list (app preset); its internal name when unknown. */
fun smartListDisplayName(name: String, resources: Resources): String =
    PresetUtils.presetMap[name]?.let(resources::getString) ?: name

@Composable
fun smartListDisplayName(name: String): String = smartListDisplayName(name, LocalResources.current)

/** Human name of built-in setting overrides (settings preset); its internal name when unknown. */
fun builtInOverridesDisplayName(name: String, resources: Resources): String =
    PresetUtils.settingsPresetMap[name]?.let(resources::getString) ?: name

@Composable
fun builtInOverridesDisplayName(name: String): String = builtInOverridesDisplayName(name, LocalResources.current)
