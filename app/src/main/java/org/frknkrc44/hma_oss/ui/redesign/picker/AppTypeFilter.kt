package org.frknkrc44.hma_oss.ui.redesign.picker

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import icu.nullptr.hidemyapplist.service.PrefManager
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.components.FilterChipRow
import org.frknkrc44.hma_oss.ui.compose.components.FilterOption

/**
 * "Type" filter shared by the Apps tab and the app picker: which kinds of apps a list shows.
 * At least one type is always on; turning off the last one is ignored.
 */
data class AppTypes(val user: Boolean = true, val system: Boolean = false) {
    init {
        require(user || system) { "At least one app type must be shown" }
    }

    /** Only user apps, the default. */
    val isDefault: Boolean get() = this == DEFAULT

    fun includes(isSystem: Boolean): Boolean = if (isSystem) system else user

    fun withUser(on: Boolean): AppTypes = if (on || system) copy(user = on) else this

    fun withSystem(on: Boolean): AppTypes = if (on || user) copy(system = on) else this

    companion object {
        val DEFAULT = AppTypes()

        /** Restores stored flags; an impossible "nothing shown" state falls back to [DEFAULT]. */
        fun of(user: Boolean, system: Boolean): AppTypes = if (user || system) AppTypes(user, system) else DEFAULT
    }
}

/** Where the type filter is stored; replaced by fakes in tests. */
interface AppTypesStore {
    var types: AppTypes
}

/**
 * Stored in shared preferences so the Apps tab and the picker behave alike. System apps keep the
 * legacy `appFilter_showSystem` key (also used by the smart list screen); user apps default to shown.
 */
object PrefManagerAppTypes : AppTypesStore {
    override var types: AppTypes
        get() = AppTypes.of(PrefManager.appFilter_showUser, PrefManager.appFilter_showSystem)
        set(value) {
            PrefManager.appFilter_showUser = value.user
            PrefManager.appFilter_showSystem = value.system
        }
}

private enum class TypeChip { USER, SYSTEM }

/**
 * The two chip groups of an app list: a single-choice "status" group and the multi-choice
 * [AppTypes] group. Both groups sit on one line separated by a divider when they fit; otherwise
 * each gets its own horizontally scrolling line. Each group is announced with its label.
 */
@Composable
fun <T> AppFilterChips(
    statusLabel: String,
    statusOptions: List<FilterOption<T>>,
    status: T,
    onStatusChange: (T) -> Unit,
    types: AppTypes,
    onTypesChange: (AppTypes) -> Unit,
    modifier: Modifier = Modifier,
) {
    val typeLabel = stringResource(R.string.app_picker_filter_type)
    val requiredState = stringResource(R.string.app_picker_filter_type_required)
    val selectedTypes = buildSet {
        if (types.user) add(TypeChip.USER)
        if (types.system) add(TypeChip.SYSTEM)
    }
    // The only type left on can't be turned off; say so instead of silently ignoring the tap.
    fun stateOf(on: Boolean) = if (on && selectedTypes.size == 1) requiredState else null
    ChipGroupsLayout(
        first = {
            FilterChipRow(
                options = statusOptions,
                selected = setOf(status),
                onSelectionChange = { next -> next.firstOrNull()?.let(onStatusChange) },
                modifier = Modifier.chipGroup(statusLabel),
            )
        },
        second = {
            FilterChipRow(
                options = listOf(
                    FilterOption(
                        TypeChip.USER,
                        stringResource(R.string.app_picker_filter_user),
                        stateDescription = stateOf(types.user),
                    ),
                    FilterOption(
                        TypeChip.SYSTEM,
                        stringResource(R.string.app_picker_filter_system),
                        stateDescription = stateOf(types.system),
                    ),
                ),
                selected = selectedTypes,
                multiSelect = true,
                onSelectionChange = { next ->
                    val updated = types
                        .withUser(TypeChip.USER in next)
                        .withSystem(TypeChip.SYSTEM in next)
                    if (updated != types) onTypesChange(updated)
                },
                modifier = Modifier.chipGroup(typeLabel),
            )
        },
        modifier = modifier,
    )
}

private fun Modifier.chipGroup(label: String) = semantics {
    isTraversalGroup = true
    contentDescription = label
}

/** [first], a vertical divider and [second] on one line when they fit, else stacked full width. */
@Composable
private fun ChipGroupsLayout(
    first: @Composable () -> Unit,
    second: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(
        contents = listOf(first, { VerticalDivider(Modifier.padding(vertical = 12.dp)) }, second),
        modifier = modifier,
    ) { (firstMeasurables, dividerMeasurables, secondMeasurables), constraints ->
        val firstM = firstMeasurables.single()
        val secondM = secondMeasurables.single()
        val dividerM = dividerMeasurables.single()
        val maxWidth = constraints.maxWidth
        val firstWidth = firstM.maxIntrinsicWidth(Constraints.Infinity)
        val secondWidth = secondM.maxIntrinsicWidth(Constraints.Infinity)
        val dividerWidth = 1.dp.roundToPx()
        val oneLine = constraints.hasBoundedWidth && firstWidth + dividerWidth + secondWidth <= maxWidth
        if (oneLine) {
            val a = firstM.measure(Constraints.fixedWidth(firstWidth))
            val b = secondM.measure(Constraints.fixedWidth(maxWidth - firstWidth - dividerWidth))
            val height = maxOf(a.height, b.height)
            val d = dividerM.measure(Constraints.fixed(dividerWidth, height))
            layout(maxWidth, height) {
                a.placeRelative(0, (height - a.height) / 2)
                d.placeRelative(firstWidth, 0)
                b.placeRelative(firstWidth + dividerWidth, (height - b.height) / 2)
            }
        } else {
            val rowConstraints = constraints.copy(minHeight = 0)
            val a = firstM.measure(rowConstraints)
            val b = secondM.measure(rowConstraints)
            val width = maxOf(a.width, b.width)
            layout(width, a.height + b.height) {
                a.placeRelative(0, 0)
                b.placeRelative(0, a.height)
            }
        }
    }
}
