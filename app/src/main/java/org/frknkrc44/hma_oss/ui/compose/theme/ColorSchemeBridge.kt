package org.frknkrc44.hma_oss.ui.compose.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Material 3 color roles that are read from the hosting Views theme.
 * Kept free of Android framework types so the mapping can be unit tested on the JVM.
 */
enum class HmaColorRole {
    Primary, OnPrimary, PrimaryContainer, OnPrimaryContainer, InversePrimary,
    Secondary, OnSecondary, SecondaryContainer, OnSecondaryContainer,
    Tertiary, OnTertiary, TertiaryContainer, OnTertiaryContainer,
    Background, OnBackground,
    Surface, OnSurface, SurfaceVariant, OnSurfaceVariant,
    InverseSurface, InverseOnSurface,
    Error, OnError, ErrorContainer, OnErrorContainer,
    Outline, OutlineVariant,
    SurfaceBright, SurfaceDim,
    SurfaceContainerLowest, SurfaceContainerLow, SurfaceContainer,
    SurfaceContainerHigh, SurfaceContainerHighest,
}

/**
 * Builds a Compose [ColorScheme] from ARGB values resolved from the Views theme.
 * Roles the theme does not define keep the Material 3 baseline value.
 */
fun buildHmaColorScheme(
    isDark: Boolean,
    resolve: (HmaColorRole) -> Int?,
): ColorScheme {
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    fun color(role: HmaColorRole, fallback: Color): Color = resolve(role)?.let { Color(it) } ?: fallback

    val primary = color(HmaColorRole.Primary, base.primary)
    return base.copy(
        primary = primary,
        onPrimary = color(HmaColorRole.OnPrimary, base.onPrimary),
        primaryContainer = color(HmaColorRole.PrimaryContainer, base.primaryContainer),
        onPrimaryContainer = color(HmaColorRole.OnPrimaryContainer, base.onPrimaryContainer),
        inversePrimary = color(HmaColorRole.InversePrimary, base.inversePrimary),
        secondary = color(HmaColorRole.Secondary, base.secondary),
        onSecondary = color(HmaColorRole.OnSecondary, base.onSecondary),
        secondaryContainer = color(HmaColorRole.SecondaryContainer, base.secondaryContainer),
        onSecondaryContainer = color(HmaColorRole.OnSecondaryContainer, base.onSecondaryContainer),
        tertiary = color(HmaColorRole.Tertiary, base.tertiary),
        onTertiary = color(HmaColorRole.OnTertiary, base.onTertiary),
        tertiaryContainer = color(HmaColorRole.TertiaryContainer, base.tertiaryContainer),
        onTertiaryContainer = color(HmaColorRole.OnTertiaryContainer, base.onTertiaryContainer),
        background = color(HmaColorRole.Background, base.background),
        onBackground = color(HmaColorRole.OnBackground, base.onBackground),
        surface = color(HmaColorRole.Surface, base.surface),
        onSurface = color(HmaColorRole.OnSurface, base.onSurface),
        surfaceVariant = color(HmaColorRole.SurfaceVariant, base.surfaceVariant),
        onSurfaceVariant = color(HmaColorRole.OnSurfaceVariant, base.onSurfaceVariant),
        surfaceTint = primary,
        inverseSurface = color(HmaColorRole.InverseSurface, base.inverseSurface),
        inverseOnSurface = color(HmaColorRole.InverseOnSurface, base.inverseOnSurface),
        error = color(HmaColorRole.Error, base.error),
        onError = color(HmaColorRole.OnError, base.onError),
        errorContainer = color(HmaColorRole.ErrorContainer, base.errorContainer),
        onErrorContainer = color(HmaColorRole.OnErrorContainer, base.onErrorContainer),
        outline = color(HmaColorRole.Outline, base.outline),
        outlineVariant = color(HmaColorRole.OutlineVariant, base.outlineVariant),
        surfaceBright = color(HmaColorRole.SurfaceBright, base.surfaceBright),
        surfaceDim = color(HmaColorRole.SurfaceDim, base.surfaceDim),
        surfaceContainerLowest = color(HmaColorRole.SurfaceContainerLowest, base.surfaceContainerLowest),
        surfaceContainerLow = color(HmaColorRole.SurfaceContainerLow, base.surfaceContainerLow),
        surfaceContainer = color(HmaColorRole.SurfaceContainer, base.surfaceContainer),
        surfaceContainerHigh = color(HmaColorRole.SurfaceContainerHigh, base.surfaceContainerHigh),
        surfaceContainerHighest = color(HmaColorRole.SurfaceContainerHighest, base.surfaceContainerHighest),
    )
}
