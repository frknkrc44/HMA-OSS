package org.frknkrc44.hma_oss.ui.redesign.overview

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import org.frknkrc44.hma_oss.ui.compose.util.composeView

/** Fix issues (`nav_fix_issue`): migrate or uninstall the HMA/HMAL builds that limit the module. */
class FixIssueFragment : Fragment() {
    private val viewModel: FixIssueViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        composeView {
            FixIssueScreen(viewModel, onBack = { findNavController().navigateUp() })
        }

    override fun onStart() {
        super.onStart()
        // Picks up modules uninstalled through the system dialog
        viewModel.refresh()
    }
}
