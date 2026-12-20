package org.frknkrc44.hma_oss.ui.redesign.appdetail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import org.frknkrc44.hma_oss.ui.redesign.shell.DetailPane
import org.frknkrc44.hma_oss.ui.redesign.shell.DetailPaneHost

/**
 * App detail embedded in the right pane of the Apps tab (wide windows). Same editor and
 * ViewModel as [AppDetailFragment]; the ViewModel lives as long as [packageName] is shown.
 * The top bar shows a close button calling [onClose]; links to lists, profiles and setting
 * overrides still open full-screen destinations.
 */
@Composable
fun AppDetailPane(packageName: String, onClose: () -> Unit) {
    val currentOnClose by rememberUpdatedState(onClose)
    val host = remember { DetailPaneHost(onClose = { currentOnClose() }) }
    DetailPane(key = "app-detail:$packageName", host = host) {
        val viewModel: AppDetailViewModel = viewModel(
            factory = viewModelFactory { initializer { AppDetailViewModel(DetailTarget.App(packageName)) } },
        )
        LifecycleResumeEffect(viewModel) {
            viewModel.refreshFilterCount()
            onPauseOrDispose { }
        }
        AppDetailScreen(viewModel, onBack = host.onClose)
    }
}
