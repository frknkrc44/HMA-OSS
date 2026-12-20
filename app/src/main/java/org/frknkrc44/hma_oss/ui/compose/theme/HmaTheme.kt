package org.frknkrc44.hma_oss.ui.compose.theme

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.AttrRes
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.android.material.color.MaterialColors
import org.frknkrc44.hma_oss.R
import androidx.appcompat.R as AppCompatR
import com.google.android.material.R as MaterialR

/** App-specific colors that Material 3 has no role for. */
@Immutable
data class HmaExtendedColors(
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    /** The window shows the wallpaper; screens must not paint an opaque background. */
    val isWallpaperMode: Boolean,
    /** Dark theme with pure-black surfaces enabled. */
    val isPureBlack: Boolean,
)

private val DefaultExtendedColors = HmaExtendedColors(
    warning = Color(0xFF785900),
    warningContainer = Color(0xFFFFDF9E),
    onWarningContainer = Color(0xFF261A00),
    isWallpaperMode = false,
    isPureBlack = false,
)

val LocalHmaExtendedColors = staticCompositionLocalOf { DefaultExtendedColors }

/** Extended color roles provided by [HmaTheme]. */
val MaterialTheme.hmaColors: HmaExtendedColors
    @Composable
    @ReadOnlyComposable
    get() = LocalHmaExtendedColors.current

/** Monospace style for package names and setting keys. */
val Typography.packageName: TextStyle
    get() = bodySmall.copy(fontFamily = FontFamily.Monospace)

/** Spacing and sizing tokens from the design system. */
object HmaDimens {
    val ScreenPadding = 16.dp
    val ScreenPaddingWide = 24.dp
    val RowMinHeightOneLine = 56.dp
    val RowMinHeightTwoLines = 72.dp
    val RowMinHeightThreeLines = 88.dp
    val AppIconSize = 40.dp
    val AppIconSizeLarge = 56.dp
    val IconSize = 24.dp
    val EmptyStateIconSize = 48.dp
    val MinTouchTarget = 48.dp
}

/**
 * Compose theme for screen content. Colors are taken from the hosting Context's Views theme, so
 * dynamic color, the selected theme color, dark mode, pure black and wallpaper mode applied by
 * MainActivity are matched automatically.
 *
 * @param colorScheme overrides the scheme derived from the Views theme (tests only).
 */
@Composable
fun HmaTheme(
    colorScheme: ColorScheme? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isDark = (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    val scheme = colorScheme ?: remember(context, isDark) { context.hmaColorScheme(isDark) }
    val extended = remember(context, isDark, scheme) { context.hmaExtendedColors(isDark, scheme) }

    CompositionLocalProvider(LocalHmaExtendedColors provides extended) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography(),
            shapes = Shapes(),
            content = content,
        )
    }
}

private fun HmaColorRole.themeAttr(): Int = when (this) {
    HmaColorRole.Primary -> AppCompatR.attr.colorPrimary
    HmaColorRole.OnPrimary -> MaterialR.attr.colorOnPrimary
    HmaColorRole.PrimaryContainer -> MaterialR.attr.colorPrimaryContainer
    HmaColorRole.OnPrimaryContainer -> MaterialR.attr.colorOnPrimaryContainer
    HmaColorRole.InversePrimary -> MaterialR.attr.colorPrimaryInverse
    HmaColorRole.Secondary -> MaterialR.attr.colorSecondary
    HmaColorRole.OnSecondary -> MaterialR.attr.colorOnSecondary
    HmaColorRole.SecondaryContainer -> MaterialR.attr.colorSecondaryContainer
    HmaColorRole.OnSecondaryContainer -> MaterialR.attr.colorOnSecondaryContainer
    HmaColorRole.Tertiary -> MaterialR.attr.colorTertiary
    HmaColorRole.OnTertiary -> MaterialR.attr.colorOnTertiary
    HmaColorRole.TertiaryContainer -> MaterialR.attr.colorTertiaryContainer
    HmaColorRole.OnTertiaryContainer -> MaterialR.attr.colorOnTertiaryContainer
    HmaColorRole.Background -> android.R.attr.colorBackground
    HmaColorRole.OnBackground -> MaterialR.attr.colorOnBackground
    HmaColorRole.Surface -> MaterialR.attr.colorSurface
    HmaColorRole.OnSurface -> MaterialR.attr.colorOnSurface
    HmaColorRole.SurfaceVariant -> MaterialR.attr.colorSurfaceVariant
    HmaColorRole.OnSurfaceVariant -> MaterialR.attr.colorOnSurfaceVariant
    HmaColorRole.InverseSurface -> MaterialR.attr.colorSurfaceInverse
    HmaColorRole.InverseOnSurface -> MaterialR.attr.colorOnSurfaceInverse
    HmaColorRole.Error -> AppCompatR.attr.colorError
    HmaColorRole.OnError -> MaterialR.attr.colorOnError
    HmaColorRole.ErrorContainer -> MaterialR.attr.colorErrorContainer
    HmaColorRole.OnErrorContainer -> MaterialR.attr.colorOnErrorContainer
    HmaColorRole.Outline -> MaterialR.attr.colorOutline
    HmaColorRole.OutlineVariant -> MaterialR.attr.colorOutlineVariant
    HmaColorRole.SurfaceBright -> MaterialR.attr.colorSurfaceBright
    HmaColorRole.SurfaceDim -> MaterialR.attr.colorSurfaceDim
    HmaColorRole.SurfaceContainerLowest -> MaterialR.attr.colorSurfaceContainerLowest
    HmaColorRole.SurfaceContainerLow -> MaterialR.attr.colorSurfaceContainerLow
    HmaColorRole.SurfaceContainer -> MaterialR.attr.colorSurfaceContainer
    HmaColorRole.SurfaceContainerHigh -> MaterialR.attr.colorSurfaceContainerHigh
    HmaColorRole.SurfaceContainerHighest -> MaterialR.attr.colorSurfaceContainerHighest
}

/** Resolves the current Views theme into a Compose [ColorScheme]. */
fun Context.hmaColorScheme(isDark: Boolean): ColorScheme =
    buildHmaColorScheme(isDark) { role -> MaterialColors.getColorOrNull(this, role.themeAttr()) }

private fun Context.themeBoolean(@AttrRes attr: Int): Boolean {
    val array = obtainStyledAttributes(intArrayOf(attr))
    return try {
        array.getBoolean(0, false)
    } finally {
        array.recycle()
    }
}

private fun Context.hmaExtendedColors(isDark: Boolean, scheme: ColorScheme): HmaExtendedColors {
    fun res(id: Int) = Color(ContextCompat.getColor(this, id))
    return if (isDark) {
        HmaExtendedColors(
            warning = res(R.color.md_theme_material_amber_dark_primary),
            warningContainer = res(R.color.md_theme_material_amber_dark_primaryContainer),
            onWarningContainer = res(R.color.md_theme_material_amber_dark_onPrimaryContainer),
            isWallpaperMode = themeBoolean(android.R.attr.windowShowWallpaper),
            isPureBlack = scheme.surface == Color.Black,
        )
    } else {
        HmaExtendedColors(
            warning = res(R.color.md_theme_material_amber_light_primary),
            warningContainer = res(R.color.md_theme_material_amber_light_primaryContainer),
            onWarningContainer = res(R.color.md_theme_material_amber_light_onPrimaryContainer),
            isWallpaperMode = themeBoolean(android.R.attr.windowShowWallpaper),
            isPureBlack = false,
        )
    }
}
