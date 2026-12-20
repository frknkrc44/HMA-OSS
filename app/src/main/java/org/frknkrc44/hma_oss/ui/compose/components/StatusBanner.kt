package org.frknkrc44.hma_oss.ui.compose.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.HmaPreviews
import org.frknkrc44.hma_oss.ui.compose.theme.HmaTheme
import org.frknkrc44.hma_oss.ui.compose.theme.hmaColors

enum class StatusBannerVariant { Success, Warning, Error, Info }

/**
 * Status card with icon, title, body and up to two actions ([secondaryActionLabel] is shown
 * before the primary action). The state is always carried by [title]/[body]; color only
 * reinforces it. Changes are announced politely.
 */
@Composable
fun StatusBanner(
    title: String,
    variant: StatusBannerVariant,
    modifier: Modifier = Modifier,
    body: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    icon: Painter? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val extended = MaterialTheme.hmaColors
    val (container, content) = when (variant) {
        StatusBannerVariant.Success -> colors.primaryContainer to colors.onPrimaryContainer
        StatusBannerVariant.Warning -> extended.warningContainer to extended.onWarningContainer
        StatusBannerVariant.Error -> colors.errorContainer to colors.onErrorContainer
        StatusBannerVariant.Info -> colors.surfaceContainerHigh to colors.onSurface
    }
    val defaultIcon = when (variant) {
        StatusBannerVariant.Success -> R.drawable.ic_check_circle_24
        StatusBannerVariant.Warning -> R.drawable.ic_warning_24
        StatusBannerVariant.Error -> R.drawable.ic_error_24
        StatusBannerVariant.Info -> R.drawable.outline_info_24
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = container,
        contentColor = content,
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.semantics(mergeDescendants = true) {
                    liveRegion = LiveRegionMode.Polite
                },
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    painter = icon ?: painterResource(defaultIcon),
                    contentDescription = null,
                    modifier = Modifier.size(HmaDimens.IconSize),
                )
                Spacer(Modifier.width(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    if (body != null) {
                        Text(body, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            val hasPrimary = actionLabel != null && onAction != null
            val hasSecondary = secondaryActionLabel != null && onSecondaryAction != null
            if (hasPrimary || hasSecondary) {
                val buttonColors = ButtonDefaults.textButtonColors(
                    contentColor = if (variant == StatusBannerVariant.Info) colors.primary else content,
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (secondaryActionLabel != null && onSecondaryAction != null) {
                        TextButton(onClick = onSecondaryAction, colors = buttonColors) { Text(secondaryActionLabel) }
                    }
                    if (actionLabel != null && onAction != null) {
                        TextButton(onClick = onAction, colors = buttonColors) { Text(actionLabel) }
                    }
                }
            }
        }
    }
}

@HmaPreviews
@Composable
private fun StatusBannerPreview() {
    HmaTheme {
        Surface(color = Color.Transparent) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                StatusBanner(
                    title = "Protection active",
                    body = "12 restricted apps · 312 queries filtered",
                    variant = StatusBannerVariant.Success,
                )
                StatusBanner(
                    title = "Module not hooked",
                    body = "Reboot after enabling the module.",
                    variant = StatusBannerVariant.Warning,
                    actionLabel = "Learn more",
                    onAction = {},
                )
                StatusBanner(
                    title = "Service not running",
                    body = "Changes are read-only until the service starts.",
                    variant = StatusBannerVariant.Error,
                    actionLabel = "Retry",
                    onAction = {},
                )
                StatusBanner(
                    title = "Update available",
                    variant = StatusBannerVariant.Info,
                    actionLabel = "Update",
                    onAction = {},
                )
            }
        }
    }
}
