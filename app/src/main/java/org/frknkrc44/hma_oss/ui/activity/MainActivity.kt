package org.frknkrc44.hma_oss.ui.activity

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.Insets
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.DynamicColorsOptions
import icu.nullptr.hidemyapplist.MyApp.Companion.hmaApp
import icu.nullptr.hidemyapplist.service.PrefManager
import icu.nullptr.hidemyapplist.service.ServiceClient
import icu.nullptr.hidemyapplist.ui.util.ThemeUtils
import icu.nullptr.hidemyapplist.util.ConfigUtils
import org.frknkrc44.hma_oss.BuildConfig
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.StatusRepository
import org.frknkrc44.hma_oss.databinding.ActivityMainBinding
import org.frknkrc44.hma_oss.ui.redesign.shell.NavigationChrome
import org.frknkrc44.hma_oss.ui.redesign.shell.TopLevelDestinations
import kotlin.math.max

class MainActivity : AppCompatActivity() {
    var readyToKill: Boolean = true
    var currentConfiguration: Configuration? = null

    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController
    private var navigationChrome = NavigationChrome.None

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        // I add this manually because the E2E code is not working like I want
        // They should give us a separate method to set it for enableEdgeToEdge
        // Source: https://github.com/androidx/androidx/blob/c0f9aabcf6f32029249ac7647711744b68e2a003/activity/activity/src/main/java/androidx/activity/EdgeToEdge.kt#L299
        window.isNavigationBarContrastEnforced = !PrefManager.systemWallpaper

        if (DynamicColors.isDynamicColorAvailable()) {
            DynamicColors.applyToActivityIfAvailable(
                this,
                DynamicColorsOptions.Builder().also {
                    if (!ThemeUtils.isSystemAccent)
                        it.setThemeOverlay(ThemeUtils.getColorThemeStyleRes(this))
                }.build()
            )
        } else {
            theme.applyStyle(ThemeUtils.getColorThemeStyleRes(this), true)
        }

        currentConfiguration = resources.configuration

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupNavigation()

        // Starts polling the service and loads its config (the legacy home screen used to do it).
        StatusRepository.instance
    }

    private fun setupNavigation() {
        val navHost = supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        navController = navHost.navController

        for (navView in listOf(binding.bottomNav, binding.navRail)) {
            // Item ids equal destination ids: NavigationUI keeps a back stack per tab.
            navView.setupWithNavController(navController)
            // Reselecting the current tab returns to its root.
            navView.setOnItemReselectedListener { item ->
                navController.popBackStack(item.itemId, false)
            }
            if (PrefManager.systemWallpaper) navView.background?.alpha = 0xAA
        }

        navController.addOnDestinationChangedListener { _, destination, _ ->
            // currentConfiguration follows onConfigurationChanged; resources.configuration may keep the
            // values copied in attachBaseContext.
            val width = (currentConfiguration ?: resources.configuration).screenWidthDp
            updateNavigationChrome(destination.id, width)
        }

        // The visible bar/rail draws behind the system bar on its side, so screens must not pad for it.
        ViewCompat.setOnApplyWindowInsetsListener(binding.navHostFragment) { _, insets ->
            contentInsets(insets)
        }
        padForSystemBars(binding.navRail, bottomOnly = false)
        padForSystemBars(binding.bottomNav, bottomOnly = true)
        binding.bottomNav.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top != oldBottom - oldTop) ViewCompat.requestApplyInsets(binding.root)
        }
    }

    /**
     * Replaces the Material views' own inset handling so the rail also avoids display cutouts
     * (landscape) and both views take exactly the sides that [contentInsets] removes from the
     * content: the rail its start, top and bottom; the bottom bar its bottom, left and right.
     */
    private fun padForSystemBars(view: View, bottomOnly: Boolean) {
        val base = Insets.of(view.paddingLeft, view.paddingTop, view.paddingRight, view.paddingBottom)
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ltr = v.layoutDirection == View.LAYOUT_DIRECTION_LTR
            v.setPadding(
                base.left + if (bottomOnly || ltr) bars.left else 0,
                base.top + if (bottomOnly) 0 else bars.top,
                base.right + if (bottomOnly || !ltr) bars.right else 0,
                base.bottom + bars.bottom,
            )
            insets
        }
    }

    private fun updateNavigationChrome(destinationId: Int?, screenWidthDp: Int) {
        val chrome = TopLevelDestinations.chromeFor(destinationId, screenWidthDp)
        if (chrome == navigationChrome) return
        navigationChrome = chrome

        binding.bottomNav.isVisible = chrome == NavigationChrome.BottomBar
        binding.navRail.isVisible = chrome == NavigationChrome.Rail
        ViewCompat.requestApplyInsets(binding.root)
    }

    private fun contentInsets(insets: WindowInsetsCompat): WindowInsetsCompat {
        val chrome = navigationChrome
        if (chrome == NavigationChrome.None) return insets

        val railOnLeft = binding.root.layoutDirection == View.LAYOUT_DIRECTION_LTR
        fun Insets.covered() = when (chrome) {
            NavigationChrome.BottomBar -> Insets.of(left, top, right, 0)
            NavigationChrome.Rail -> if (railOnLeft) Insets.of(0, top, right, bottom) else Insets.of(left, top, 0, bottom)
            NavigationChrome.None -> this
        }

        val builder = WindowInsetsCompat.Builder(insets)
        for (type in COVERED_INSET_TYPES) {
            builder.setInsets(type, insets.getInsets(type).covered())
        }
        if (chrome == NavigationChrome.BottomBar) {
            // The keyboard overlaps the bar; content only needs the part above it.
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            builder.setInsets(
                WindowInsetsCompat.Type.ime(),
                Insets.of(ime.left, ime.top, ime.right, max(0, ime.bottom - binding.bottomNav.height)),
            )
        }
        return builder.build()
    }

    override fun onApplyThemeResource(theme: Resources.Theme, resid: Int, first: Boolean) {
        super.onApplyThemeResource(theme, resid, first)

        theme.applyStyle(ThemeUtils.getOverlayThemeStyleRes(this), true)

        applyWallpaperBackgroundColor()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)

        if (isNightModeEnabled(currentConfiguration) != isNightModeEnabled(newConfig)) {
            readyToKill = false
            recreate()
        } else if (::navController.isInitialized) {
            updateNavigationChrome(navController.currentDestination?.id, newConfig.screenWidthDp)
        }

        currentConfiguration = newConfig
    }

    override fun onSupportNavigateUp(): Boolean {
        return navController.navigateUp() || super.onSupportNavigateUp()
    }

    override fun attachBaseContext(newBase: Context?) {
        super.attachBaseContext(getLocaleAppliedContext(newBase))
    }

    override fun onDestroy() {
        if (readyToKill) {
            ServiceClient.forceStop(BuildConfig.APPLICATION_ID)
        } else {
            readyToKill = true
        }

        super.onDestroy()
    }

    fun applyWallpaperBackgroundColor(value: Int = PrefManager.systemWallpaperAlpha) {
        if (PrefManager.systemWallpaper) {
            val color = (value shl 24) + if (ThemeUtils.isNightMode(this)) {
                0x00000000
            } else {
                0x00FFFFFF
            }

            window.setBackgroundDrawable(color.toDrawable())
        }
    }

    private fun getLocaleAppliedContext(context: Context?): Context? {
        val config = hmaApp.resources.configuration
        config.setLocale(ConfigUtils.getLocale())

        return context?.createConfigurationContext(config)
    }

    private fun isNightModeEnabled(config: Configuration?) = config?.uiMode?.and(Configuration.UI_MODE_NIGHT_MASK)

    private companion object {
        /** Inset types (individually, so their sides stay independent) taken by the bar or rail. */
        val COVERED_INSET_TYPES = intArrayOf(
            WindowInsetsCompat.Type.statusBars(),
            WindowInsetsCompat.Type.navigationBars(),
            WindowInsetsCompat.Type.captionBar(),
            WindowInsetsCompat.Type.tappableElement(),
            WindowInsetsCompat.Type.systemGestures(),
            WindowInsetsCompat.Type.mandatorySystemGestures(),
            WindowInsetsCompat.Type.displayCutout(),
        )
    }
}
