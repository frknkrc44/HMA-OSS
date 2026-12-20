package org.frknkrc44.hma_oss.ui.redesign.overview

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import org.frknkrc44.hma_oss.ui.compose.util.composeView

/** Overview tab (start destination): status, counts, quick actions and items needing attention. */
class OverviewFragment : Fragment() {
    private val viewModel: OverviewViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        composeView {
            OverviewScreen(viewModel)
        }

    override fun onStart() {
        super.onStart()
        // Like the legacy home screen: re-check the service and show startup dialogs on every start
        viewModel.onStart()
    }
}
