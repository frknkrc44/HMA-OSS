package org.frknkrc44.hma_oss.zygote.service

import icu.nullptr.hidemyapplist.common.CollectionUtils.removeIfWithCount
import icu.nullptr.hidemyapplist.common.FilterHolder
import icu.nullptr.hidemyapplist.common.PresetCache
import icu.nullptr.hidemyapplist.common.RiskyPackageUtils
import java.util.concurrent.ConcurrentHashMap

class HMAServiceDataHolder {
    private val filterCountLock = Any()

    private data class UidEntry(val caller: String, val queries: MutableSet<String>)

    private val uidHideCache = ConcurrentHashMap<Int, UidEntry>()

    private val uidPackagesCache = ConcurrentHashMap<Int, Array<String>>()

    @Volatile
    var presetCache = PresetCache()
        internal set

    @Volatile
    var filterHolder = FilterHolder()
        internal set

    fun addIntoPresetCache(preset: String, packageName: String): Boolean {
        var returnedValue = false

        returnedValue = returnedValue or (presetCache.cache[preset]?.add(packageName) ?: false)
        if (RiskyPackageUtils.instance.appHasGMSConnection(packageName, true)) {
            returnedValue = returnedValue or presetCache.riskyPackageCache.add(packageName)
        }

        return returnedValue
    }

    fun removeFromPresetCache(preset: String, packageName: String): Boolean {
        var returnedValue = false

        returnedValue = returnedValue or (presetCache.cache[preset]?.remove(packageName) ?: false)
        returnedValue = returnedValue or presetCache.riskyPackageCache.remove(packageName)

        return returnedValue
    }

    fun findCallerByUid(uid: Int) = uidHideCache[uid]?.caller

    fun shouldHideFromUid(uid: Int, query: String?): Boolean {
        if (query == null) return false

        return uidHideCache[uid]?.queries?.contains(query) == true
    }

    fun shouldHideFromUidMultiple(uid: Int, vararg queries: String): Boolean {
        for (query in queries) {
            if (shouldHideFromUid(uid, query)) {
                return true
            }
        }

        return false
    }

    fun putShouldHideUidCache(uid: Int, caller: String, query: String) {
        uidHideCache.computeIfAbsent(uid) {
            UidEntry(caller, ConcurrentHashMap.newKeySet())
        }.queries.add(query)
    }

    fun clearUidCache() {
        uidHideCache.clear()
        uidPackagesCache.clear()
    }

    fun increaseFilterCount(
        uid: Int?,
        amount: Int = 1,
        filterType: FilterHolder.FilterType,
        writeFilterCount: () -> Unit,
    ) {
        if (uid == null || amount < 1) return

        val caller = findCallerByUid(uid) ?: return

        return increaseFilterCount(caller, amount, filterType, writeFilterCount)
    }

    fun increaseFilterCount(
        caller: String?,
        amount: Int = 1,
        filterType: FilterHolder.FilterType,
        writeFilterCount: () -> Unit,
    ) {
        if (caller == null || amount < 1) return

        synchronized(filterCountLock) {
            if (!filterHolder.filterCounts.containsKey(caller)) {
                filterHolder.filterCounts[caller] = FilterHolder.FilterCount()
            }

            val filterCount = filterHolder.filterCounts[caller]!!
            when (filterType) {
                FilterHolder.FilterType.PACKAGE_MANAGER -> filterCount.packageManagerCount += amount
                FilterHolder.FilterType.ACTIVITY_LAUNCH -> filterCount.activityLaunchCount += amount
                FilterHolder.FilterType.INSTALLER -> filterCount.installerCount += amount
                FilterHolder.FilterType.SETTINGS -> filterCount.settingsCount += amount
                FilterHolder.FilterType.OTHERS -> filterCount.othersCount += amount
            }
        }

        writeFilterCount()
    }

    val totalFilterCount get() = synchronized(filterCountLock) { filterHolder.totalCount }

    fun removeFilterCountsNotIn(keys: Collection<String>) = synchronized(filterCountLock) {
        filterHolder.filterCounts.removeIfWithCount { key, _ -> !keys.contains(key) }
    }

    fun clearFilterCounts() = synchronized(filterCountLock) {
        filterHolder.filterCounts.clear()
    }

    fun getDetailedFilterStats() = synchronized(filterCountLock) {
        filterHolder.toString()
    }

    fun getOrPutUidPackageCache(uid: Int, onRequest: () -> Array<String>?): Array<String> {
        val cache = uidPackagesCache[uid]
        if (cache != null) return cache

        val req = onRequest()
        if (req.isNullOrEmpty()) return arrayOf()

        uidPackagesCache[uid] = req
        return req
    }

    fun removeUidFromPackageCache(packageName: String) =
        uidPackagesCache.removeIfWithCount { _, packages -> packageName in packages }
}
