package org.frknkrc44.hma_oss.ui.compose.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class ColorSchemeBridgeTest {
    @Test
    fun resolvedRolesOverrideBaselineAndTintFollowsPrimary() {
        val scheme = buildHmaColorScheme(isDark = false) { role ->
            when (role) {
                HmaColorRole.Primary -> 0xFF112233.toInt()
                HmaColorRole.Surface -> 0xFF000000.toInt()
                HmaColorRole.SurfaceContainerHighest -> 0xFF445566.toInt()
                else -> null
            }
        }

        assertEquals(Color(0xFF112233), scheme.primary)
        assertEquals(Color(0xFF112233), scheme.surfaceTint)
        assertEquals(Color.Black, scheme.surface)
        assertEquals(Color(0xFF445566), scheme.surfaceContainerHighest)
    }

    @Test
    fun unresolvedRolesFallBackToMatchingBaseline() {
        val light = buildHmaColorScheme(isDark = false) { null }
        val dark = buildHmaColorScheme(isDark = true) { null }

        assertEquals(lightColorScheme().primary, light.primary)
        assertEquals(lightColorScheme().tertiaryContainer, light.tertiaryContainer)
        assertEquals(darkColorScheme().primary, dark.primary)
        assertEquals(darkColorScheme().surfaceContainerHighest, dark.surfaceContainerHighest)
    }
}
