package org.frknkrc44.hma_oss.zygote.hook

import android.app.usage.AppStandbyInfo
import android.app.usage.StorageStats
import android.app.usage.UsageEvents
import android.app.usage.UsageStats
import android.content.pm.PackageManager
import android.content.pm.ParceledListSlice
import android.net.NetworkStats
import android.net.NetworkStatsHistory
import android.os.Build
import android.os.ParcelableException
import com.v7878.unsafe.AndroidUnsafe
import com.v7878.unsafe.Reflection.fieldOffset
import org.frknkrc44.hma_oss.zygote.util.CollectionUtils.firstOrNullWithType
import org.frknkrc44.hma_oss.zygote.util.CollectionUtils.lastOrNullWithType
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.Logcat.logI
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.dumpArgs
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getArgument
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getObjectField
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.setObjectField
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.thisObject
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.NETWORK_STATS_COLLECTION_PRE_T_CLASS
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.NETWORK_STATS_COLLECTION_T_CLASS
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.STORAGE_STATS_SERVICE_CLASS
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.USAGE_STATS_BINDER_SERVICE_CLASS
import java.util.concurrent.atomic.AtomicReference

class UsageStatsHook : IFrameworkHook {
    override val TAG = "UsageStatsHook"

    @PublishedApi
    internal val lastFilteredApp: AtomicReference<String?> = AtomicReference(null)

    private val mEventCountOffset by lazy {
        fieldOffset(UsageEvents::class.java, "mEventCount")
    }

    @Suppress("FoldInitializerAndIfToElvis")
    override fun load() {
        hooker.apply {
            hookAfter(
                USAGE_STATS_BINDER_SERVICE_CLASS,
                "queryUsageStats",
            ) { methodName, frame, hookData ->
                @Suppress("UNCHECKED_CAST")
                val result = hookData.result as? ParceledListSlice<UsageStats> ?: return@hookAfter

                val args = frame.dumpArgs()
                val caller = args.lastOrNullWithType<String>() ?: return@hookAfter
                val isHookEnabled = service.isHookEnabled(caller)
                if (!isHookEnabled) return@hookAfter

                logD(TAG) { "@$methodName: $caller requested stats" }

                val filtered = result.list.filterTo(mutableListOf()) {
                    !service.shouldHide(caller, it.packageName)
                }

                val count = result.list.size - filtered.size
                if (count > 0) {
                    val last = lastFilteredApp.getAndSet(caller)
                    if (last != caller) logI(TAG) { "@$methodName: query from $caller" }
                    logD(TAG) { "@$methodName: $count entries hidden from $caller" }

                    service.increasePMFilterCount(caller, count)

                    hookData.result = ParceledListSlice(filtered)
                }
            }

            val helperMethod = "queryEventsHelper"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                hookAfter(
                    USAGE_STATS_BINDER_SERVICE_CLASS,
                    helperMethod,
                ) { methodName, frame, hookData ->
                    val result = hookData.result as? UsageEvents ?: return@hookAfter
                    val args = frame.dumpArgs()

                    applyUsageEventsHiding(
                        methodName,
                        result,
                    ) { args.firstOrNullWithType() }
                }
            }

            if (!isHookAvailable(USAGE_STATS_BINDER_SERVICE_CLASS, helperMethod)) {
                hookAfter(
                    USAGE_STATS_BINDER_SERVICE_CLASS,
                    "queryEvents",
                ) { methodName, frame, hookData ->
                    val result = hookData.result as? UsageEvents ?: return@hookAfter
                    val args = frame.dumpArgs()

                    applyUsageEventsHiding(
                        methodName,
                        result,
                    ) { args.firstOrNullWithType() }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    hookAfter(
                        USAGE_STATS_BINDER_SERVICE_CLASS,
                        "queryEventsWithFilter",
                    ) { methodName, frame, hookData ->
                        val result = hookData.result as? UsageEvents ?: return@hookAfter
                        val args = frame.dumpArgs()

                        applyUsageEventsHiding(
                            methodName,
                            result,
                        ) { args.firstOrNullWithType() }
                    }
                }

                hookAfter(
                    USAGE_STATS_BINDER_SERVICE_CLASS,
                    "queryEventsForUser",
                ) { methodName, frame, hookData ->
                    val result = hookData.result as? UsageEvents ?: return@hookAfter
                    val args = frame.dumpArgs()

                    applyUsageEventsHiding(
                        methodName,
                        result,
                    ) { args.firstOrNullWithType() }
                }
            }

            hookAfter(
                USAGE_STATS_BINDER_SERVICE_CLASS,
                "queryEventsForPackageForUser",
            ) { methodName, frame, hookData ->
                val result = hookData.result as? UsageEvents ?: return@hookAfter
                val args = frame.dumpArgs()

                applyUsageEventsHiding(
                    methodName,
                    result,
                ) { args.lastOrNullWithType() }
            }

            hookAfter(
                USAGE_STATS_BINDER_SERVICE_CLASS,
                "queryEventsForPackage",
            ) { methodName, frame, hookData ->
                val result = hookData.result as? UsageEvents ?: return@hookAfter
                val args = frame.dumpArgs()

                applyUsageEventsHiding(
                    methodName,
                    result,
                ) { args.lastOrNullWithType() }
            }

            hookAfter(
                USAGE_STATS_BINDER_SERVICE_CLASS,
                "getAppStandbyBucket",
            ) { methodName, frame, hookData ->
                val caller = getPackagesForUidLocal().firstOrNull {
                    service.isHookEnabled(it)
                } ?: return@hookAfter

                val query = frame.dumpArgs().firstOrNullWithType<String>() ?: return@hookAfter

                if (service.shouldHide(caller, query)) {
                    val last = lastFilteredApp.getAndSet(caller)
                    if (last != caller) logI(TAG) { "@$methodName: query from $caller" }
                    logD(TAG) { "@$methodName: insecure query from $caller" }
                    service.increasePMFilterCount(caller)
                    hookData.throwable =
                        IllegalArgumentException("Cannot get standby bucket for non existent package ($query)")
                }
            }

            hookAfter(
                USAGE_STATS_BINDER_SERVICE_CLASS,
                "getAppMinStandbyBucket",
            ) { methodName, frame, hookData ->
                val caller = getPackagesForUidLocal().firstOrNull {
                    service.isHookEnabled(it)
                } ?: return@hookAfter

                val query = frame.dumpArgs().firstOrNullWithType<String>() ?: return@hookAfter

                if (service.shouldHide(caller, query)) {
                    val last = lastFilteredApp.getAndSet(caller)
                    if (last != caller) logI(TAG) { "@$methodName: query from $caller" }
                    logD(TAG) { "@$methodName: insecure query from $caller" }
                    service.increasePMFilterCount(caller)
                    hookData.throwable =
                        IllegalArgumentException("Cannot get min standby bucket for non existent package ($query)")
                }
            }

            hookAfter(
                USAGE_STATS_BINDER_SERVICE_CLASS,
                "getAppStandbyBuckets",
            ) { methodName, _, hookData ->
                @Suppress("UNCHECKED_CAST") // I know what I do
                val result = hookData.result as? ParceledListSlice<AppStandbyInfo> ?: return@hookAfter
                val list = result.list
                if (list.isEmpty()) return@hookAfter

                val caller = getPackagesForUidLocal().firstOrNull {
                    service.isHookEnabled(it)
                } ?: return@hookAfter

                val filtered = list.filterTo(mutableListOf()) {
                    !service.shouldHide(caller, it.mPackageName)
                }

                val count = list.size - filtered.size
                if (count > 0) {
                    val last = lastFilteredApp.getAndSet(caller)
                    if (last != caller) logI(TAG) { "@$methodName: query from $caller" }
                    logD(TAG) { "@$methodName: $count entries hidden from $caller" }
                    service.increasePMFilterCount(caller, count)
                    hookData.result = ParceledListSlice(filtered)
                }
            }

            hookAfter(
                USAGE_STATS_BINDER_SERVICE_CLASS,
                "isAppInactive",
            ) { methodName, frame, hookData ->
                val caller = getPackagesForUidLocal().firstOrNull {
                    service.isHookEnabled(it)
                } ?: return@hookAfter

                val query = frame.dumpArgs().firstOrNullWithType<String>() ?: return@hookAfter

                if (service.shouldHide(caller, query)) {
                    val last = lastFilteredApp.getAndSet(caller)
                    if (last != caller) logI(TAG) { "@$methodName: query from $caller" }
                    logD(TAG) { "@$methodName: insecure query from $caller" }
                    service.increasePMFilterCount(caller)
                    hookData.result = false
                }
            }

            hookAfter(
                STORAGE_STATS_SERVICE_CLASS,
                "queryStatsForPackage",
            ) { methodName, frame, hookData ->
                val stats = hookData.result as? StorageStats
                if (stats == null) return@hookAfter
                val args = frame.dumpArgs()

                val secondArg = args[2] ?: return@hookAfter
                val caller = args.lastOrNullWithType<String>() ?: return@hookAfter
                val targets = resolvePNFromArg(secondArg)

                if (service.shouldHideMultiple(caller, *targets)) {
                    val last = lastFilteredApp.getAndSet(caller)
                    if (last != caller) logI(TAG) { "@$methodName: query from $caller" }
                    logD(TAG) { "@$methodName: insecure query from $caller" }

                    hookData.throwable = ParcelableException(
                        PackageManager.NameNotFoundException(targets.first()))
                }
            }

            hookAfter(
                STORAGE_STATS_SERVICE_CLASS,
                "queryStatsForUid",
            ) { methodName, frame, hookData ->
                val stats = hookData.result as? StorageStats
                if (stats == null) return@hookAfter
                val args = frame.dumpArgs()

                val secondArg = args[2] ?: return@hookAfter
                val caller = args.lastOrNullWithType<String>() ?: return@hookAfter
                val targets = resolvePNFromArg(secondArg)

                if (service.shouldHideMultiple(caller, *targets)) {
                    val last = lastFilteredApp.getAndSet(caller)
                    if (last != caller) logI(TAG) { "@$methodName: query from $caller" }
                    logD(TAG) { "@$methodName: insecure query from $caller" }
                    service.increasePMFilterCount(caller)

                    hookData.result = newStorageStats(stats, secondArg)
                }
            }

            hookAfter(
                STORAGE_STATS_SERVICE_CLASS,
                "getCacheQuotaBytes",
            ) { methodName, frame, hookData ->
                val args = frame.dumpArgs()
                val caller = args.lastOrNullWithType<String>() ?: return@hookAfter
                val targetUid = args.lastOrNullWithType<Int>() ?: return@hookAfter
                val targets = getPackagesForUidLocal(targetUid)
                if (service.shouldHideMultiple(caller, *targets)) {
                    val last = lastFilteredApp.getAndSet(caller)
                    if (last != caller) logI(TAG) { "@$methodName: query from $caller" }
                    logD(TAG) { "@$methodName: insecure query from $caller" }
                    service.increasePMFilterCount(caller)

                    hookData.result = defaultQuota
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                hookAfter(
                    STORAGE_STATS_SERVICE_CLASS,
                    "queryArtManagedStats",
                ) { methodName, frame, hookData ->
                    val caller = getPackagesForUidLocal().firstOrNull {
                        service.isHookEnabled(it)
                    } ?: return@hookAfter

                    val target = frame.getArgument(1) as? String
                    if (target.isNullOrEmpty()) {
                        val old = hookData.result as StorageStats

                        val uid = frame.getArgument(3) as Int
                        val targets = getPackagesForUidLocal(uid)
                        if (service.shouldHideMultiple(caller, *targets)) {
                            val last = lastFilteredApp.getAndSet(caller)
                            if (last != caller) logI(TAG) { "@$methodName: query from $caller" }
                            logD(TAG) { "@$methodName: insecure query from $caller" }
                            service.increasePMFilterCount(caller)

                            hookData.result = newStorageStats(old, uid)
                        }
                    } else {
                        if (service.shouldHide(caller, target)) {
                            val last = lastFilteredApp.getAndSet(caller)
                            if (last != caller) logI(TAG) { "@$methodName: query from $caller" }
                            logD(TAG) { "@$methodName: insecure query from $caller" }
                            service.increasePMFilterCount(caller)

                            hookData.throwable = ParcelableException(
                                PackageManager.NameNotFoundException(target))
                        }
                    }
                }
            }

            val nsCollectionClazz = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                NETWORK_STATS_COLLECTION_T_CLASS
            } else {
                NETWORK_STATS_COLLECTION_PRE_T_CLASS
            }

            hookAfter(
                nsCollectionClazz,
                "getHistory"
            ) { methodName, frame, hookData ->
                val callingUid = frame.getArgument(10) as? Int ?: return@hookAfter
                val caller = getPackagesForUidLocal(callingUid).firstOrNull {
                    service.isHookEnabled(it)
                } ?: return@hookAfter

                val targetUid = frame.getArgument(3) as? Int ?: return@hookAfter
                val targets = getPackagesForUidLocal(targetUid)

                if (service.shouldHideMultiple(caller, *targets)) {
                    val fields = frame.getArgument(6) as Int
                    val millis = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        getObjectField(frame.thisObject, "mBucketDurationMillis")
                    } else {
                        getObjectField(frame.thisObject, "mBucketDuration")
                    } as Long

                    val last = lastFilteredApp.getAndSet(caller)
                    if (last != caller) logI(TAG) { "@$methodName: query from $caller" }
                    logD(TAG) { "@$methodName: insecure query from $caller" }
                    service.increasePMFilterCount(caller)

                    hookData.result = NetworkStatsHistory(
                        millis,
                        0,
                        fields,
                    )
                }
            }

            hookAfter(
                nsCollectionClazz,
                "getSummary",
            ) { methodName, frame, hookData ->
                val callingUid = frame.getArgument(5) as? Int ?: return@hookAfter
                val caller = getPackagesForUidLocal(callingUid).firstOrNull {
                    service.isHookEnabled(it)
                } ?: return@hookAfter

                val result = hookData.result as NetworkStats
                val entries = mutableListOf<NetworkStats.Entry>()
                for (i in 0 ..< result.size()) {
                    val entry = result.getValues(i, null)
                    val targets = getPackagesForUidLocal(entry.uid)
                    if (!service.shouldHideMultiple(caller, *targets)) {
                        entries.add(entry)
                    }
                }

                val filteredEntryCount = result.size() - entries.size
                if (filteredEntryCount < 1) return@hookAfter

                val last = lastFilteredApp.getAndSet(caller)
                if (last != caller) logI(TAG) { "@$methodName: query from $caller" }
                logD(TAG) { "@$methodName: $filteredEntryCount entries hidden from $caller" }
                service.increasePMFilterCount(caller, filteredEntryCount)

                hookData.result = NetworkStats(result.elapsedRealtime, entries.size).apply {
                    for (entry in entries) {
                        insertEntryCompat(entry)
                    }
                }
            }

            hookAfter(
                nsCollectionClazz,
                "getRelevantUids",
                2,
            ) { methodName, frame, hookData ->
                val result = hookData.result as? IntArray ?: return@hookAfter
                if (result.isEmpty()) return@hookAfter

                val callingUid = frame.getArgument(2) as? Int ?: return@hookAfter
                val caller = getPackagesForUidLocal(callingUid).firstOrNull {
                    service.isHookEnabled(it)
                } ?: return@hookAfter

                val filtered = result.filterNot {
                    service.shouldHideMultiple(
                        caller,
                        *getPackagesForUidLocal(it),
                    )
                }
                val filteredEntryCount = result.size - filtered.size
                if (filteredEntryCount < 1) return@hookAfter

                val last = lastFilteredApp.getAndSet(caller)
                if (last != caller) logI(TAG) { "@$methodName: query from $caller" }
                logD(TAG) { "@$methodName: $filteredEntryCount entries hidden from $caller" }
                service.increasePMFilterCount(caller, filteredEntryCount)

                hookData.result = filtered.toIntArray()
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private inline fun applyUsageEventsHiding(
        methodName: String,
        events: UsageEvents,
        getCaller: () -> String?,
    ) {
        val eventsList = getObjectField(events, "mEventsToWrite") as? List<UsageEvents.Event> ?: return

        val caller = getCaller() ?: return
        val isHookEnabled = service.isHookEnabled(caller)
        if (!isHookEnabled) return

        val pool = (getObjectField(events, "mStringPool") as? Array<String> ?: emptyArray()).toMutableSet()
        val poolToRemove = mutableSetOf<String>()
        val filtered = eventsList.filterNotTo(mutableListOf()) { event ->
            (service.shouldHideMultiple(caller, event.packageName, event.getTaskRootPackage())).apply {
                if (this) {
                    event.packageName?.let { poolToRemove.add(it) }
                    event.className?.let { poolToRemove.add(it) }
                    event.getTaskRootPackage()?.let { poolToRemove.add(it) }
                    event.getTaskRootClass()?.let { poolToRemove.add(it) }
                }
            }
        }

        val count = eventsList.size - filtered.size
        if (count > 0) {
            if (poolToRemove.isNotEmpty()) {
                for (event in filtered) {
                    event.packageName?.let { poolToRemove.remove(it) }
                    event.className?.let { poolToRemove.remove(it) }
                    event.getTaskRootPackage()?.let { poolToRemove.remove(it) }
                    event.getTaskRootClass()?.let { poolToRemove.remove(it) }
                }

                pool.removeAll(poolToRemove)
            }

            val last = lastFilteredApp.getAndSet(caller)
            if (last != caller) logI(TAG) { "@$methodName: query from $caller" }
            logD(TAG) { "@$methodName: $count entries hidden from $caller" }

            service.increasePMFilterCount(caller, count)

            setObjectField(events, "mEventsToWrite", filtered)
            AndroidUnsafe.putInt(events, mEventCountOffset, filtered.size)

            if (pool.isNotEmpty()) {
                setObjectField(events, "mStringPool", pool.toTypedArray())
            }
        }
    }

    private fun UsageEvents.Event.getTaskRootPackage() =
        getObjectField(this, "mTaskRootPackage") as? String

    private fun UsageEvents.Event.getTaskRootClass() =
        getObjectField(this, "mTaskRootClass") as? String

    private fun newStorageStats(old: StorageStats, secondArg: Any) =
        StorageStats::class.java.getDeclaredConstructor().newInstance().apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                if (secondArg is String) {
                    setObjectField(this, "packageName", secondArg)
                } else if (secondArg is Int) {
                    setObjectField(this, "uid", secondArg)
                }

                setObjectField(this, "userHandle",
                    getObjectField(old, "userHandle"))
            }
        }

    private val defaultQuota = 64 * 1024 * 1024L

    private fun resolvePNFromArg(secondArg: Any): Array<String> {
        if (secondArg is String) {
            return arrayOf(secondArg)
        } else if (secondArg is Int) {
            return getPackagesForUidLocal(secondArg)
        }

        return arrayOf()
    }

    private fun NetworkStats.insertEntryCompat(entry: NetworkStats.Entry) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            insertEntry(entry)
        } else {
            addValues(entry)
        }
    }
}
