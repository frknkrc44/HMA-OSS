package org.frknkrc44.hma_oss.ui.redesign.library

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import icu.nullptr.hidemyapplist.common.JsonConfig
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.redesign.shell.EditFeedback
import org.frknkrc44.hma_oss.ui.redesign.shell.HmaNavigator

/**
 * What the Library screen hands to its pluggable sections ([libraryProfilesSection],
 * [libraryOverridesSection]). Sections are `LazyListScope` extensions so they add their own
 * items to the Library's single scrolling list; each item key must start with the section's
 * prefix ("profiles:" / "overrides:") to stay unique.
 *
 * Inside item content, sections may use `LocalReadOnly`, `rememberCoroutineScope()` and
 * their own ViewModels; writes go through `ConfigRepository` on `Dispatchers.IO` and are
 * reported with [feedback].
 *
 * @param config latest config snapshot (read-only; never mutate it)
 * @param navigator null in previews
 * @param feedback the Library's snackbar host with Undo support
 * @param selected item shown in the detail pane of the two-pane layout; its row is highlighted
 */
@Stable
class LibrarySectionContext(
    val config: JsonConfig,
    val navigator: HmaNavigator?,
    val feedback: EditFeedback,
    val selected: LibraryDetail? = null,
)

/** One-line placeholder row of a section that is not built yet. */
@Composable
internal fun LibraryPlaceholderRow(text: String = stringResource(R.string.library_coming_soon)) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = HmaDimens.MinTouchTarget)
            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 12.dp),
    )
}
