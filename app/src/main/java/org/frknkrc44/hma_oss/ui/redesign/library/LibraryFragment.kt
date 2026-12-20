package org.frknkrc44.hma_oss.ui.redesign.library

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import org.frknkrc44.hma_oss.ui.compose.util.composeView

/** Library tab: profiles, lists, smart lists and setting overrides. */
class LibraryFragment : Fragment() {
    private val viewModel: LibraryViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        composeView {
            LibraryScreen(viewModel)
        }
}
