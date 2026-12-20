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

/**
 * List detail. Arguments: [ListDetailFragmentArgs]; `name == null` shows the "New list" form
 * (type preset from `isWhitelist`) and turns into the created list's detail once saved.
 */
class ListDetailFragment : Fragment() {
    private val viewModel: ListDetailViewModel by viewModels {
        viewModelFactory { initializer { ListDetailViewModel(createSavedStateHandle()) } }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        composeView {
            ListDetailScreen(viewModel)
        }
}
