package org.frknkrc44.hma_oss.ui.compose.util

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import org.frknkrc44.hma_oss.ui.compose.theme.HmaTheme

/**
 * Creates a [ComposeView] for a Fragment-hosted screen, themed with [HmaTheme] and disposed
 * together with the Fragment's view. Return it from `onCreateView`.
 */
fun Fragment.composeView(content: @Composable () -> Unit): ComposeView =
    ComposeView(requireContext()).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            HmaTheme(content = content)
        }
    }
