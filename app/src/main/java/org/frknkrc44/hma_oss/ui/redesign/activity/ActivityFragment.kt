package org.frknkrc44.hma_oss.ui.redesign.activity

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import org.frknkrc44.hma_oss.ui.compose.util.composeView

/** Activity tab: per-app filter statistics and module logs. */
class ActivityFragment : Fragment() {
    private val viewModel: ActivityViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        composeView {
            ActivityScreen(viewModel)
        }
}
