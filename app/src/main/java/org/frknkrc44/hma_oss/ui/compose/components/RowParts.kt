package org.frknkrc44.hma_oss.ui.compose.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens

/**
 * Decorative image for row leading content. Accepts a [Painter], an [ImageBitmap] or any model
 * Coil can load (e.g. a Drawable or Bitmap).
 */
@Composable
internal fun RowImage(model: Any?, size: Dp, modifier: Modifier = Modifier) {
    val sized = modifier.size(size)
    when (model) {
        null -> Box(sized)
        is Painter -> Image(painter = model, contentDescription = null, modifier = sized)
        is ImageBitmap -> Image(bitmap = model, contentDescription = null, modifier = sized)
        else -> AsyncImage(model = model, contentDescription = null, modifier = sized)
    }
}

/** Decorative type icon drawn inside a tonal circle (lists, profiles, settings). */
@Composable
internal fun TonalIcon(
    painter: Painter,
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.secondaryContainer,
    content: Color = MaterialTheme.colorScheme.onSecondaryContainer,
) {
    Box(
        modifier = modifier
            .size(HmaDimens.AppIconSize)
            .clip(CircleShape)
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painter = painter, contentDescription = null, tint = content, modifier = Modifier.size(HmaDimens.IconSize))
    }
}

@Composable
internal fun TrailingChevron() {
    Icon(
        painter = painterResource(R.drawable.ic_chevron_right_24),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(HmaDimens.IconSize),
    )
}

internal val RowHorizontalGap = 16.dp

/**
 * Highlight of the row whose detail is shown next to the list (list-detail layout), exposed to
 * accessibility services as "selected".
 */
internal fun Modifier.selectedRow(selected: Boolean, color: Color): Modifier =
    if (selected) background(color).semantics { this.selected = true } else this
