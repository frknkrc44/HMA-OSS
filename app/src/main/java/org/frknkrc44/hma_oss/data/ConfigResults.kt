package org.frknkrc44.hma_oss.data

/**
 * Outcome of a [ConfigRepository] operation.
 *
 * Failures never persist anything and never push an undo entry.
 */
sealed interface EditResult<out T> {
    /**
     * @param value operation-specific description of what changed
     * @param detachedFromProfile apps whose profile link was cleared because the
     * operation changed their setup (their values are kept)
     * @param changed false when the operation was a no-op (nothing saved, no undo entry)
     */
    data class Success<out T>(
        val value: T,
        val detachedFromProfile: Set<String> = emptySet(),
        val changed: Boolean = true,
    ) : EditResult<T>

    data class Failure(val error: ConfigError) : EditResult<Nothing>

    val isSuccess get() = this is Success

    fun getOrNull(): T? = (this as? Success)?.value

    fun errorOrNull(): ConfigError? = (this as? Failure)?.error
}

/** Kinds of named config objects, used by [ConfigError.NotFound]. */
enum class ConfigObjectKind {
    /** An app template ("list" in the UI). */
    LIST,

    /** An app preset ("smart list" in the UI). */
    SMART_LIST,

    /** A settings template ("shared setting overrides" in the UI). */
    SETTINGS_TEMPLATE,

    /** A settings preset ("built-in setting overrides" in the UI). */
    SETTINGS_PRESET,

    PROFILE,
}

sealed interface ConfigError {
    /** The service is not usable for writes, see [StatusRepository.isReadOnly]. */
    data object ReadOnly : ConfigError

    data object BlankName : ConfigError

    data class DuplicateName(val name: String) : ConfigError

    data class NotFound(val kind: ConfigObjectKind, val name: String) : ConfigError

    /**
     * The list or settings template would be saved without members;
     * the service deletes empty ones, so they are rejected.
     */
    data class EmptyMembers(val name: String) : ConfigError

    /** The app has no config (hiding is not enabled for it). */
    data class NotRestricted(val packageName: String) : ConfigError

    /** The same packages were given in both "Also hide" and "Always show". */
    data class ConflictingExtraLists(val packageNames: Set<String>) : ConfigError

    data object NothingToUndo : ConfigError
}

/** Result of operations touching many apps at once. */
data class BulkChange(
    val changed: Set<String>,
    val unchanged: Set<String> = emptySet(),
)

/**
 * Consequences of switching an app between hide (blacklist) and show-only (whitelist) mode.
 *
 * @param removedLists applied lists dropped because their type does not match the new mode
 * (or because they no longer exist)
 * @param alsoHideCount size of "Also hide" after the switch; the raw extra lists are swapped
 * so the packages keep their meaning
 * @param alwaysShowCount size of "Always show" after the switch
 */
data class ModeChange(
    val packageName: String,
    val useWhitelist: Boolean,
    val removedLists: Set<String>,
    val alsoHideCount: Int,
    val alwaysShowCount: Int,
) {
    /** Same rule as the current UI: confirm when lists are dropped or extra lists exist. */
    val needsConfirmation get() = removedLists.isNotEmpty() || alsoHideCount > 0 || alwaysShowCount > 0
}

/**
 * @param added lists newly applied per app
 * @param created apps that were not restricted and got a config
 * @param incompatible lists skipped per app because their type does not match the app's mode
 */
data class AddListsChange(
    val added: Map<String, Set<String>>,
    val created: Set<String>,
    val incompatible: Map<String, Set<String>>,
)

enum class CopyMode {
    /** Union set-valued fields into restricted targets, keep their other values. */
    MERGE,

    /** Replace targets with an independent copy of the source config. */
    REPLACE,
}

/**
 * @param newApps targets without a config; they always receive a full copy
 * @param alreadyRestricted targets that already have a config
 * @param linkedTargets restricted targets linked to a profile (they get detached on MERGE
 * when their setup changes, or relinked/replaced on REPLACE)
 */
data class CopyPreview(
    val newApps: Set<String>,
    val alreadyRestricted: Set<String>,
    val linkedTargets: Set<String>,
)

/**
 * @param replaced targets that received an independent copy of the source
 * @param merged restricted targets that were merged into
 * @param skippedLists per merged target, lists of the source not applied because of mode
 */
data class CopyChange(
    val replaced: Set<String>,
    val merged: Set<String>,
    val skippedLists: Map<String, Set<String>>,
)

/**
 * @param added apps that now use the list/settings template
 * @param removed apps that no longer use it
 * @param created apps that were not restricted and got a config
 * @param incompatible requested apps whose mode does not match the list type; not applied
 */
data class UsersChange(
    val added: Set<String>,
    val removed: Set<String>,
    val created: Set<String>,
    val incompatible: Set<String> = emptySet(),
)

/** Where a list, settings template or profile is referenced. */
data class Usage(
    val apps: Set<String>,
    val profiles: Set<String> = emptySet(),
    val defaultConfig: Boolean = false,
) {
    val isUsed get() = apps.isNotEmpty() || profiles.isNotEmpty() || defaultConfig
}

/**
 * @param updatedApps linked apps whose materialized config was rewritten
 * @param defaultConfigUpdated whether "Defaults for new apps" was rewritten
 */
data class ProfileSyncChange(
    val updatedApps: Set<String>,
    val defaultConfigUpdated: Boolean,
)

/**
 * @param linked apps whose config was replaced by the profile
 * @param created apps that were not restricted and got a config
 * @param unlinked apps whose link was cleared (values kept)
 */
data class ProfileUsersChange(
    val linked: Set<String>,
    val created: Set<String>,
    val unlinked: Set<String> = emptySet(),
)
