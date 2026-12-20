package org.frknkrc44.hma_oss.ui.compose.components

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.theme.HmaIcons
import org.frknkrc44.hma_oss.ui.compose.theme.HmaPreviews
import org.frknkrc44.hma_oss.ui.compose.theme.HmaTheme

/**
 * Top bar shown in selection mode: close button, selected count (announced on change) and
 * contextual actions.
 *
 * @param title formatted count, e.g. "3 selected".
 * @param closeContentDescription e.g. "Exit selection".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionTopBar(
    title: String,
    onClose: () -> Unit,
    closeContentDescription: String,
    modifier: Modifier = Modifier,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    TopAppBar(
        title = {
            Text(
                text = title,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        },
        modifier = modifier,
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(painter = painterResource(R.drawable.ic_close_24), contentDescription = closeContentDescription)
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = colors.secondaryContainer,
            scrolledContainerColor = colors.secondaryContainer,
            titleContentColor = colors.onSecondaryContainer,
            navigationIconContentColor = colors.onSecondaryContainer,
            actionIconContentColor = colors.onSecondaryContainer,
        ),
        scrollBehavior = scrollBehavior,
    )
}

@HmaPreviews
@Composable
private fun SelectionTopBarPreview() {
    HmaTheme {
        SelectionTopBar(
            title = "3 selected",
            onClose = {},
            closeContentDescription = "Exit selection",
            actions = {
                IconButton(onClick = {}) {
                    Icon(painter = painterResource(HmaIcons.Profile), contentDescription = "Apply profile")
                }
                IconButton(onClick = {}) {
                    Icon(painter = painterResource(R.drawable.more_vert_24px), contentDescription = "More options")
                }
            },
        )
    }
}
