package org.frknkrc44.hma_oss.ui.redesign.library

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.res.stringResource
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.components.SectionHeader
import org.frknkrc44.hma_oss.ui.redesign.profiles.LibraryProfileRow
import org.frknkrc44.hma_oss.ui.redesign.profiles.ProfileDetailFragmentArgs
import org.frknkrc44.hma_oss.ui.redesign.profiles.ProfileSuggestionCard
import org.frknkrc44.hma_oss.ui.redesign.profiles.ProfileSuggestionSession
import org.frknkrc44.hma_oss.ui.redesign.profiles.ProfilesLogic
import org.frknkrc44.hma_oss.ui.redesign.shell.LocalReadOnly

/**
 * "Profiles" section of the Library (first section): a row per profile ("Hide · 3 lists",
 * "Used by 4 apps", out-of-sync warning) opening `nav_profile_detail`, the opt-in "create
 * profile from identical setups" suggestion (dismissible for the session) and a one-line
 * explanation while there are no profiles. Item keys start with "profiles:".
 */
fun LazyListScope.libraryProfilesSection(context: LibrarySectionContext) {
    val profiles = ProfilesLogic.profileItems(context.config, LibraryLogic.defaultCollator())
    // Read here so dismissing recomputes the section
    val suggestion = ProfilesLogic.suggestions(context.config, ProfileSuggestionSession.dismissed).firstOrNull()

    item(key = "profiles:header", contentType = "header") {
        val readOnly = LocalReadOnly.current
        SectionHeader(
            title = stringResource(R.string.library_section_profiles),
            actionLabel = if (readOnly) null else stringResource(R.string.profiles_new_profile),
            onAction = if (readOnly) {
                null
            } else {
                {
                    context.navigator?.navigate(R.id.nav_profile_detail, ProfileDetailFragmentArgs(name = null).toBundle())
                }
            },
        )
    }
    if (suggestion != null) {
        item(key = "profiles:suggestion", contentType = "suggestion") {
            ProfileSuggestionCard(group = suggestion, config = context.config, feedback = context.feedback)
        }
    }
    if (profiles.isEmpty()) {
        item(key = "profiles:empty", contentType = "placeholder") {
            LibraryPlaceholderRow(stringResource(R.string.profiles_empty))
        }
    } else {
        items(profiles, key = { "profiles:${it.name}" }, contentType = { "profile" }) { item ->
            LibraryProfileRow(item, context.navigator, selected = (context.selected as? LibraryDetail.Profile)?.name == item.name)
        }
    }
}
