package org.frknkrc44.hma_oss.ui.redesign.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatDelegate
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import icu.nullptr.hidemyapplist.MyApp.Companion.hmaApp
import icu.nullptr.hidemyapplist.ui.util.recreateMainActivity
import icu.nullptr.hidemyapplist.util.ConfigUtils.getLocale
import org.frknkrc44.hma_oss.ui.activity.MainActivity
import org.frknkrc44.hma_oss.ui.compose.util.composeView

/**
 * Settings (top-bar action of top-level screens). Data isolation and About are sub-pages of
 * this destination so the navigation graph stays unchanged.
 */
class SettingsV2Fragment : Fragment() {

    private val viewModel: SettingsViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val host = SettingsHostActions(
            onBack = { findNavController().navigateUp() },
            recreate = { restart -> recreateMainActivity(restart) },
            applyLocale = { tag -> hmaApp.reloadLocale(getLocale(tag)) },
            applyNightMode = { mode -> AppCompatDelegate.setDefaultNightMode(mode) },
            applyWallpaperAlpha = { alpha -> (activity as? MainActivity)?.applyWallpaperBackgroundColor(alpha) },
        )
        return composeView { SettingsRoute(viewModel, host) }
    }

    override fun onResume() {
        super.onResume()
        // The legacy screen refreshed the data isolation summary on resume
        viewModel.reload()
    }
}
