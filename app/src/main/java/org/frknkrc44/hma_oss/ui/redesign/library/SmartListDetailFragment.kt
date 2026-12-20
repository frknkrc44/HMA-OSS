package org.frknkrc44.hma_oss.ui.redesign.library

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

/** Smart list detail. Arguments: [SmartListDetailFragmentArgs]. */
class SmartListDetailFragment : Fragment() {
    private val viewModel: SmartListDetailViewModel by viewModels {
        viewModelFactory { initializer { SmartListDetailViewModel(createSavedStateHandle()) } }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        composeView {
            SmartListDetailScreen(viewModel)
        }
}
