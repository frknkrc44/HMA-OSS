package org.frknkrc44.hma_oss.ui.redesign.library

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.components.ListRow
import org.frknkrc44.hma_oss.ui.compose.components.SectionHeader
import org.frknkrc44.hma_oss.ui.compose.theme.HmaIcons
import org.frknkrc44.hma_oss.ui.compose.util.builtInOverridesDisplayName
import org.frknkrc44.hma_oss.ui.redesign.overrides.DefaultOverrideSource
import org.frknkrc44.hma_oss.ui.redesign.overrides.OverrideLogic
import org.frknkrc44.hma_oss.ui.redesign.overrides.OverrideSetDetailFragmentArgs

/**
 * "Setting overrides" section of the Library (last section): shared sets
 * (`nav_override_set_detail`) and read-only built-in sets. Item keys start with "overrides:".
 */
fun LazyListScope.libraryOverridesSection(context: LibrarySectionContext) {
    val config = context.config
    val navigator = context.navigator
    val shared = OverrideLogic.sharedSummaries(config, LibraryLogic.defaultCollator())
    val source = DefaultOverrideSource
    val builtIn = OverrideLogic.builtInSummaries(config, source.builtInNames) { source.builtInItems(it)?.size ?: 0 }

    item(key = "overrides:header", contentType = "header") {
        SectionHeader(
            title = stringResource(R.string.library_section_overrides),
            actionLabel = stringResource(R.string.overrides_new_set),
            onAction = { navigator?.navigate(R.id.nav_override_set_detail, OverrideSetDetailFragmentArgs(name = null).toBundle()) },
        )
    }
    if (shared.isEmpty()) {
        item(key = "overrides:empty", contentType = "placeholder") {
            LibraryPlaceholderRow(stringResource(R.string.overrides_library_empty))
        }
    }
    items(shared, key = { "overrides:shared:${it.name}" }, contentType = { "list" }) { set ->
        ListRow(
            title = set.name,
            subtitle = OverrideLogic.sharedSubtitle(set).joinedText(),
            icon = painterResource(HmaIcons.SharedSettingOverrides),
            selected = context.selected == LibraryDetail.OverrideSet(set.name, builtIn = false),
            onClickLabel = stringResource(R.string.library_open, set.name),
            onClick = {
                navigator?.navigate(R.id.nav_override_set_detail, OverrideSetDetailFragmentArgs(name = set.name).toBundle())
            },
        )
    }
    items(builtIn, key = { "overrides:builtin:${it.name}" }, contentType = { "list" }) { set ->
        val title = builtInOverridesDisplayName(set.name)
        ListRow(
            title = title,
            subtitle = OverrideLogic.builtInSubtitle(set).joinedText(),
            icon = painterResource(R.drawable.outline_settings_24),
            smart = true,
            selected = context.selected == LibraryDetail.OverrideSet(set.name, builtIn = true),
            onClickLabel = stringResource(R.string.library_open, title),
            onClick = {
                navigator?.navigate(
                    R.id.nav_override_set_detail,
                    OverrideSetDetailFragmentArgs(name = set.name, builtIn = true).toBundle(),
                )
            },
        )
    }
}
