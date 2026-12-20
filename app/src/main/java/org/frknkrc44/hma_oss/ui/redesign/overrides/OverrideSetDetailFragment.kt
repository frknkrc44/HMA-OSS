package org.frknkrc44.hma_oss.ui.redesign.overrides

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

/**
 * Setting override set detail ([OverrideSetDetailFragmentArgs]): a shared set (`name`, null =
 * "New set"), a read-only built-in set (`builtIn`), or the per-app overrides of `packageName`.
 */
class OverrideSetDetailFragment : Fragment() {
    private val viewModel: OverrideSetDetailViewModel by viewModels {
        viewModelFactory { initializer { OverrideSetDetailViewModel(createSavedStateHandle()) } }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        composeView {
            OverrideSetDetailScreen(viewModel)
        }
}
