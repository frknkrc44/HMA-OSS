package org.frknkrc44.hma_oss.ui.redesign.appdetail

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.Fragment
import androidx.fragment.app.setFragmentResult
import androidx.fragment.app.viewModels
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.components.EmptyState
import org.frknkrc44.hma_oss.ui.compose.util.composeView
import org.frknkrc44.hma_oss.ui.redesign.shell.HmaScreen

/**
 * App detail editor. Exactly one target per [AppDetailFragmentArgs]: `packageName` (an app),
 * `profileName` (a profile body), `editDefaults` (Defaults for new apps) or `bulkPackages`
 * (several apps set up together). Every change is saved immediately and can be undone from its
 * snackbar, except for bulk setup: its draft is applied at once and reported to the previous
 * screen with the [BulkSetupResult.KEY] fragment result.
 */
class AppDetailFragment : Fragment() {
    private val args by navArgs<AppDetailFragmentArgs>()

    private val target: DetailTarget? by lazy {
        DetailTarget.fromArgs(args.packageName, args.profileName, args.editDefaults, args.bulkPackages)
    }

    private val viewModel: AppDetailViewModel by viewModels {
        viewModelFactory {
            initializer { AppDetailViewModel(requireNotNull(target), savedStateHandle = createSavedStateHandle()) }
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        composeView {
            val onBack: () -> Unit = { findNavController().navigateUp() }
            if (target == null) {
                HmaScreen(title = stringResource(R.string.shell_title_app_detail), onBack = onBack) { padding ->
                    EmptyState(
                        icon = painterResource(R.drawable.ic_error_24),
                        title = stringResource(R.string.app_detail_invalid_target),
                        modifier = Modifier.padding(padding),
                    )
                }
            } else {
                AppDetailScreen(viewModel, onBack, onBulkApplied = { result ->
                    setFragmentResult(BulkSetupResult.KEY, BulkSetupResult.toBundle(result))
                    findNavController().navigateUp()
                })
            }
        }

    override fun onResume() {
        super.onResume()
        if (target != null) viewModel.refreshFilterCount()
    }
}
