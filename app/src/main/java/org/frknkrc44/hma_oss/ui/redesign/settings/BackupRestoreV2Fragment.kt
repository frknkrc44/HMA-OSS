package org.frknkrc44.hma_oss.ui.redesign.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import org.frknkrc44.hma_oss.ui.compose.util.composeView

/** Backup & restore (from Settings): one screen with a backup and a restore action. */
class BackupRestoreV2Fragment : Fragment() {

    private val viewModel: BackupRestoreViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        composeView {
            BackupRestoreRoute(viewModel, onBack = { findNavController().navigateUp() })
        }
}
