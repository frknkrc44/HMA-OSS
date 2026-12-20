package org.frknkrc44.hma_oss.ui.compose.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.HmaPreviews
import org.frknkrc44.hma_oss.ui.compose.theme.HmaTheme

/**
 * @param stateDescription replaces the default selected/not selected announcement, e.g. to say
 * why a selected chip can't be turned off.
 */
data class FilterOption<T>(val key: T, val label: String, val stateDescription: String? = null)

/**
 * Horizontally scrolling filter chips. In single-select mode exactly one option stays selected;
 * in multi-select mode any subset (including none) can be selected.
 */
@Composable
fun <T> FilterChipRow(
    options: List<FilterOption<T>>,
    selected: Set<T>,
    onSelectionChange: (Set<T>) -> Unit,
    modifier: Modifier = Modifier,
    multiSelect: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = HmaDimens.ScreenPadding),
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(contentPadding)
            .then(if (multiSelect) Modifier else Modifier.selectableGroup()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            val isSelected = option.key in selected
            FilterChip(
                selected = isSelected,
                onClick = {
                    val next = when {
                        !multiSelect -> setOf(option.key)
                        isSelected -> selected - option.key
                        else -> selected + option.key
                    }
                    if (next != selected) onSelectionChange(next)
                },
                label = { Text(option.label) },
                modifier = option.stateDescription?.let { state ->
                    Modifier.semantics { stateDescription = state }
                } ?: Modifier,
                leadingIcon = if (isSelected) {
                    {
                        Icon(
                            painter = painterResource(R.drawable.check_24px),
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                        )
                    }
                } else {
                    null
                },
            )
        }
    }
}

@HmaPreviews
@Composable
private fun FilterChipRowPreview() {
    HmaTheme {
        Surface {
            var selected by remember { mutableStateOf(setOf("restricted")) }
            FilterChipRow(
                options = listOf(
                    FilterOption("all", "All"),
                    FilterOption("restricted", "Restricted"),
                    FilterOption("unrestricted", "Not restricted"),
                    FilterOption("system", "System"),
                ),
                selected = selected,
                onSelectionChange = { selected = it },
            )
        }
    }
}
