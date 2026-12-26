package icu.nullptr.hidemyapplist.common.settings_presets

import android.provider.Settings
import icu.nullptr.hidemyapplist.common.Constants

class AccessibilityPreset : BasePreset(NAME) {
    companion object {
        const val NAME = "accessibility"
    }

    override val settingsKVPairs = listOf(
        ReplacementItem(
            Settings.Secure.ACCESSIBILITY_ENABLED,
            "0",
            Constants.SETTINGS_SECURE,
        ),
        ReplacementItem(
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            null,
            Constants.SETTINGS_SECURE,
        ),
        ReplacementItem(
            Settings.Secure.TOUCH_EXPLORATION_ENABLED,
            "0",
            Constants.SETTINGS_SECURE,
        ),
        ReplacementItem(
            Constants.ENABLED_NOTIFICATION_LISTENERS,
            null,
            Constants.SETTINGS_SECURE,
        ),
        ReplacementItem(
            Constants.ENABLED_NOTIFICATION_ASSISTANT,
            null,
            Constants.SETTINGS_SECURE,
        ),
    )
}
