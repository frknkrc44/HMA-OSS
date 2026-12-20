package org.frknkrc44.hma_oss.ui.redesign.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.components.StatusBannerVariant
import org.frknkrc44.hma_oss.ui.compose.theme.hmaColors

/**
 * Which read-only states the user has already seen explained in this process. The banner opens
 * expanded the first time a state appears and stays a single line on later screens.
 */
internal object ReadOnlyBannerMemory {
    private val seen = mutableSetOf<String>()

    fun isFirstView(key: String): Boolean = key !in seen

    fun markSeen(key: String) {
        seen += key
    }
}

/**
 * Compact read-only banner of [HmaScreen]: one line with the reason and its action; the
 * explanation ([spec] body) is behind an expand button. Overview shows the full status card instead.
 */
@Composable
internal fun ReadOnlyBanner(
    spec: ReadOnlyBannerSpec,
    onAction: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val key = spec.title.toString()
    var expanded by rememberSaveable(key) { mutableStateOf(ReadOnlyBannerMemory.isFirstView(key)) }
    DisposableEffect(key) {
        ReadOnlyBannerMemory.markSeen(key)
        onDispose { }
    }

    val colors = MaterialTheme.colorScheme
    val extended = MaterialTheme.hmaColors
    val (container, content) = when (spec.variant) {
        StatusBannerVariant.Success -> colors.primaryContainer to colors.onPrimaryContainer
        StatusBannerVariant.Warning -> extended.warningContainer to extended.onWarningContainer
        StatusBannerVariant.Error -> colors.errorContainer to colors.onErrorContainer
        StatusBannerVariant.Info -> colors.surfaceContainerHigh to colors.onSurface
    }
    val icon = when (spec.variant) {
        StatusBannerVariant.Success -> R.drawable.ic_check_circle_24
        StatusBannerVariant.Warning -> R.drawable.ic_warning_24
        StatusBannerVariant.Error -> R.drawable.ic_error_24
        StatusBannerVariant.Info -> R.drawable.outline_info_24
    }
    val title = spec.title.asString()
    val body = spec.body.asString()
    val actionLabel = spec.actionLabel?.let { stringResource(it) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = container,
        contentColor = content,
    ) {
        Column(Modifier.padding(start = 12.dp, end = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
                // Wraps the action under the title when both don't fit (large fonts, narrow windows)
                FlowRow(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    if (actionLabel != null && onAction != null) {
                        TextButton(
                            onClick = onAction,
                            modifier = Modifier.align(Alignment.CenterVertically),
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = if (spec.variant == StatusBannerVariant.Info) colors.primary else content,
                            ),
                        ) { Text(actionLabel) }
                    }
                }
                val stateText = stringResource(
                    if (expanded) R.string.shell_expanded else R.string.shell_collapsed,
                )
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.semantics { stateDescription = stateText },
                ) {
                    Icon(
                        painterResource(R.drawable.keyboard_arrow_down_24px),
                        contentDescription = stringResource(R.string.shell_banner_details),
                        modifier = Modifier.rotate(if (expanded) 180f else 0f),
                    )
                }
            }
            AnimatedVisibility(visible = expanded) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 32.dp, end = 12.dp, bottom = 12.dp),
                )
            }
        }
    }
}
