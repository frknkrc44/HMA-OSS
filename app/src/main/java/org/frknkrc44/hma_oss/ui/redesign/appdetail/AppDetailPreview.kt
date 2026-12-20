package org.frknkrc44.hma_oss.ui.redesign.appdetail

import org.frknkrc44.hma_oss.data.EffectiveVisibility
import org.frknkrc44.hma_oss.data.EffectiveVisibility.Reason

/** Why packages in a [PreviewGroup] are hidden from / kept visible to the app. */
sealed interface PreviewGroupKind {
    data object AlsoHide : PreviewGroupKind
    data class List(val name: String) : PreviewGroupKind
    data class SmartList(val name: String) : PreviewGroupKind

    /** Show-only mode: not allowed by any list. */
    data object NotAllowed : PreviewGroupKind

    data object AlwaysShow : PreviewGroupKind

    /** Show-only mode: allowed by an allow list. */
    data class AllowedByList(val name: String) : PreviewGroupKind

    /** Show-only mode with "Exclude system apps". */
    data object SystemApp : PreviewGroupKind

    /** Framework components the module never hides. */
    data object Protected : PreviewGroupKind

    /** Would be hidden by a list or smart list, but kept for Google services. */
    data object GoogleServices : PreviewGroupKind
}

data class PreviewGroup(val kind: PreviewGroupKind, val packages: List<String>)

/**
 * Preview of what an app can see, grouped by reason.
 *
 * @param hidden groups of hidden packages: Also hide, lists (applied order), smart lists, not allowed
 * @param keptVisible noteworthy visible packages (Always show, allowed by lists, system apps,
 * protected components, Google services); plain "visible by default" packages are omitted
 */
data class PreviewResult(
    val hiddenCount: Int,
    val hidden: List<PreviewGroup>,
    val keptVisible: List<PreviewGroup>,
)

object PreviewGrouping {
    /**
     * Groups [result]; packages in a group are sorted with [sortKey] (e.g. the label).
     * Group order follows the service's precedence; lists and smart lists keep [listOrder].
     */
    fun group(
        result: EffectiveVisibility.Result,
        listOrder: kotlin.collections.List<String> = emptyList(),
        sortKey: (String) -> String = { it },
    ): PreviewResult {
        val listIndex: (String) -> Int = { name -> listOrder.indexOf(name).let { if (it < 0) Int.MAX_VALUE else it } }
        fun groups(entries: kotlin.collections.List<EffectiveVisibility.Entry>, kindOf: (Reason) -> PreviewGroupKind?) =
            entries.mapNotNull { entry -> kindOf(entry.reason)?.let { it to entry.packageName } }
                .groupBy({ it.first }, { it.second })
                .map { (kind, packages) -> PreviewGroup(kind, packages.sortedBy(sortKey)) }
                .sortedWith(compareBy({ order(it.kind) }, { indexOf(it.kind, listIndex) }))

        val hidden = groups(result.hidden) { reason ->
            when (reason) {
                Reason.Extra -> PreviewGroupKind.AlsoHide
                is Reason.List -> PreviewGroupKind.List(reason.name)
                is Reason.SmartList -> PreviewGroupKind.SmartList(reason.name)
                Reason.ModeDefault -> PreviewGroupKind.NotAllowed
                else -> null
            }
        }
        val visible = groups(result.visible) { reason ->
            when (reason) {
                Reason.Extra -> PreviewGroupKind.AlwaysShow
                is Reason.List -> PreviewGroupKind.AllowedByList(reason.name)
                Reason.SystemApp -> PreviewGroupKind.SystemApp
                Reason.Protected -> PreviewGroupKind.Protected
                is Reason.GmsConnection -> PreviewGroupKind.GoogleServices
                else -> null
            }
        }
        return PreviewResult(result.hidden.size, hidden, visible)
    }

    private fun indexOf(kind: PreviewGroupKind, listIndex: (String) -> Int): Int = when (kind) {
        is PreviewGroupKind.List -> listIndex(kind.name)
        is PreviewGroupKind.SmartList -> listIndex(kind.name)
        is PreviewGroupKind.AllowedByList -> listIndex(kind.name)
        else -> 0
    }

    private fun order(kind: PreviewGroupKind): Int = when (kind) {
        PreviewGroupKind.AlsoHide -> 0
        is PreviewGroupKind.List -> 1
        is PreviewGroupKind.SmartList -> 2
        PreviewGroupKind.NotAllowed -> 3
        PreviewGroupKind.AlwaysShow -> 4
        is PreviewGroupKind.AllowedByList -> 5
        PreviewGroupKind.SystemApp -> 6
        PreviewGroupKind.GoogleServices -> 7
        PreviewGroupKind.Protected -> 8
    }
}
