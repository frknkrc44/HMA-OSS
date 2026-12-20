package org.frknkrc44.hma_oss.ui.redesign.profiles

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
 * Profile detail. Arguments: [ProfileDetailFragmentArgs]; `name == null` shows the "New profile"
 * form and turns into the created profile's detail once saved.
 */
class ProfileDetailFragment : Fragment() {
    private val viewModel: ProfileDetailViewModel by viewModels {
        viewModelFactory { initializer { ProfileDetailViewModel(createSavedStateHandle()) } }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        composeView {
            ProfileDetailScreen(viewModel)
        }
}
