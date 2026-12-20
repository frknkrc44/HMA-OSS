package org.frknkrc44.hma_oss.ui.redesign.apps

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import org.frknkrc44.hma_oss.ui.compose.util.composeView
import org.frknkrc44.hma_oss.ui.redesign.appdetail.BulkSetupResult

/** Apps tab: installed apps with their restriction summary, filters and selection mode. */
class AppsFragment : Fragment() {
    private val viewModel: AppsViewModel by viewModels {
        viewModelFactory { initializer { AppsViewModel(createSavedStateHandle()) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        parentFragmentManager.setFragmentResultListener(BulkSetupResult.KEY, this) { _, bundle ->
            viewModel.onBulkSetupApplied(BulkSetupResult.fromBundle(bundle))
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        composeView {
            AppsScreen(viewModel)
        }
}
