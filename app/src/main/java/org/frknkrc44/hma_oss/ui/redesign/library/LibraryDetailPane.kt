package org.frknkrc44.hma_oss.ui.redesign.library

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.redesign.overrides.OverrideSetDetailFragmentArgs
import org.frknkrc44.hma_oss.ui.redesign.overrides.OverrideSetDetailScreen
import org.frknkrc44.hma_oss.ui.redesign.overrides.OverrideSetDetailViewModel
import org.frknkrc44.hma_oss.ui.redesign.profiles.ProfileDetailFragmentArgs
import org.frknkrc44.hma_oss.ui.redesign.profiles.ProfileDetailScreen
import org.frknkrc44.hma_oss.ui.redesign.profiles.ProfileDetailViewModel

/**
 * A Library item shown in the detail pane of the two-pane Library (wide windows).
 *
 * Lists, smart lists, profiles and shared/built-in setting override sets open in the pane.
 * "New …" forms (no name yet) and per-app setting overrides keep their full-screen destination.
 */
sealed interface LibraryDetail {
    data class List(val name: String, val isWhitelist: Boolean) : LibraryDetail
    data class SmartList(val name: String) : LibraryDetail
    data class Profile(val name: String) : LibraryDetail
    data class OverrideSet(val name: String, val builtIn: Boolean) : LibraryDetail

    /** Full-screen destination and Safe Args showing the same item. */
    fun destination(): Pair<Int, Bundle> = when (this) {
        is List -> R.id.nav_list_detail to ListDetailFragmentArgs(name, isWhitelist).toBundle()
        is SmartList -> R.id.nav_smart_list_detail to SmartListDetailFragmentArgs(name).toBundle()
        is Profile -> R.id.nav_profile_detail to ProfileDetailFragmentArgs(name).toBundle()
        is OverrideSet -> R.id.nav_override_set_detail to OverrideSetDetailFragmentArgs(name, builtIn).toBundle()
    }

    companion object {
        /**
         * The pane item for a navigation to [destinationId] with the given arguments, or null if
         * that destination stays full screen.
         */
        fun route(
            destinationId: Int,
            name: String?,
            isWhitelist: Boolean = false,
            builtIn: Boolean = false,
            packageName: String? = null,
        ): LibraryDetail? {
            if (name == null) return null
            return when (destinationId) {
                R.id.nav_list_detail -> List(name, isWhitelist)
                R.id.nav_smart_list_detail -> SmartList(name)
                R.id.nav_profile_detail -> Profile(name)
                R.id.nav_override_set_detail -> if (packageName == null) OverrideSet(name, builtIn) else null
                else -> null
            }
        }

        /** [route] for a navigation request with its Safe Args bundle. */
        fun fromNavigation(destinationId: Int, args: Bundle?): LibraryDetail? {
            if (args == null) return null
            return runCatching { fromArgs(destinationId, args) }.getOrNull()
        }

        private fun fromArgs(destinationId: Int, args: Bundle): LibraryDetail? {
            return when (destinationId) {
                R.id.nav_list_detail -> ListDetailFragmentArgs.fromBundle(args).let {
                    route(destinationId, it.name, isWhitelist = it.isWhitelist)
                }
                R.id.nav_smart_list_detail -> route(destinationId, SmartListDetailFragmentArgs.fromBundle(args).name)
                R.id.nav_profile_detail -> route(destinationId, ProfileDetailFragmentArgs.fromBundle(args).name)
                R.id.nav_override_set_detail -> OverrideSetDetailFragmentArgs.fromBundle(args).let {
                    route(destinationId, it.name, builtIn = it.builtIn, packageName = it.packageName)
                }
                else -> null
            }
        }

        private const val LIST = "list"
        private const val SMART = "smart"
        private const val PROFILE = "profile"
        private const val OVERRIDES = "overrides"

        fun encode(detail: LibraryDetail): kotlin.collections.List<String> = when (detail) {
            is List -> listOf(LIST, detail.name, detail.isWhitelist.toString())
            is SmartList -> listOf(SMART, detail.name)
            is Profile -> listOf(PROFILE, detail.name)
            is OverrideSet -> listOf(OVERRIDES, detail.name, detail.builtIn.toString())
        }

        fun decode(values: kotlin.collections.List<String>): LibraryDetail? {
            val name = values.getOrNull(1) ?: return null
            return when (values[0]) {
                LIST -> List(name, values.getOrNull(2).toBoolean())
                SMART -> SmartList(name)
                PROFILE -> Profile(name)
                OVERRIDES -> OverrideSet(name, values.getOrNull(2).toBoolean())
                else -> null
            }
        }

        val Saver: Saver<LibraryDetail?, Any> = listSaver(
            save = { if (it == null) emptyList() else encode(it) },
            restore = { if (it.isEmpty()) null else decode(it) },
        )
    }
}

/** The detail screen of [detail]; must be called inside a `DetailPane` keyed by [detail]. */
@Composable
internal fun LibraryDetailContent(detail: LibraryDetail) {
    when (detail) {
        is LibraryDetail.List -> ListDetailScreen(
            viewModel(factory = viewModelFactory {
                initializer { ListDetailViewModel(ListDetailFragmentArgs(detail.name, detail.isWhitelist).toSavedStateHandle()) }
            }),
        )
        is LibraryDetail.SmartList -> SmartListDetailScreen(
            viewModel(factory = viewModelFactory {
                initializer { SmartListDetailViewModel(SmartListDetailFragmentArgs(detail.name).toSavedStateHandle()) }
            }),
        )
        is LibraryDetail.Profile -> ProfileDetailScreen(
            viewModel(factory = viewModelFactory {
                initializer { ProfileDetailViewModel(ProfileDetailFragmentArgs(detail.name).toSavedStateHandle()) }
            }),
        )
        is LibraryDetail.OverrideSet -> OverrideSetDetailScreen(
            viewModel(factory = viewModelFactory {
                initializer {
                    OverrideSetDetailViewModel(OverrideSetDetailFragmentArgs(detail.name, detail.builtIn).toSavedStateHandle())
                }
            }),
        )
    }
}
