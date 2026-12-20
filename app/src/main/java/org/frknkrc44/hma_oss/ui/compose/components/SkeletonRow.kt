package org.frknkrc44.hma_oss.ui.compose.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.HmaPreviews
import org.frknkrc44.hma_oss.ui.compose.theme.HmaTheme
import org.frknkrc44.hma_oss.ui.compose.util.rememberReducedMotion

/**
 * Loading placeholder shaped like an [AppRow]. Pulses unless animations are disabled.
 *
 * @param loadingDescription spoken text (e.g. "Loading"); pass null on all but one row so
 * screen readers do not repeat it.
 */
@Composable
fun SkeletonRow(
    modifier: Modifier = Modifier,
    loadingDescription: String? = null,
    showSummary: Boolean = true,
) {
    val alpha = if (rememberReducedMotion()) {
        1f
    } else {
        val transition = rememberInfiniteTransition(label = "skeleton")
        val pulse by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.4f,
            animationSpec = infiniteRepeatable(tween(durationMillis = 800), RepeatMode.Reverse),
            label = "skeletonAlpha",
        )
        pulse
    }
    val placeholder = MaterialTheme.colorScheme.surfaceContainerHighest

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = HmaDimens.RowMinHeightTwoLines)
            .clearAndSetSemantics {
                if (loadingDescription != null) contentDescription = loadingDescription
            }
            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp)
            .alpha(alpha),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(HmaDimens.AppIconSize)
                .clip(CircleShape)
                .background(placeholder),
        )
        Spacer(Modifier.width(RowHorizontalGap))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Bar(widthFraction = 0.5f, color = placeholder)
            Bar(widthFraction = 0.7f, color = placeholder)
            if (showSummary) Bar(widthFraction = 0.4f, color = placeholder)
        }
    }
}

@Composable
private fun Bar(widthFraction: Float, color: Color) {
    Box(
        Modifier
            .fillMaxWidth(widthFraction)
            .height(12.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(color),
    )
}

@HmaPreviews
@Composable
private fun SkeletonRowPreview() {
    HmaTheme {
        Surface {
            Column(Modifier.padding(vertical = 8.dp)) {
                SkeletonRow(loadingDescription = "Loading")
                SkeletonRow(showSummary = false)
            }
        }
    }
}
