package org.frknkrc44.hma_oss.zygote.hook

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.IntentFilter
import android.os.Binder
import icu.nullptr.hidemyapplist.common.Utils.getCallingUser
import org.frknkrc44.hma_oss.zygote.service.SystemServerHook
import org.frknkrc44.hma_oss.zygote.util.CrossUserUtils.enforceCrossUserPermissionNoThrow
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.Logcat.logI
import org.frknkrc44.hma_oss.zygote.util.PackageSettingsUtils.getPreferredActivities
import org.frknkrc44.hma_oss.zygote.util.UserManagerUtils.isUserExists
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getArgument
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getObjectField
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.thisObject
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.ENFORCE_CROSS_USER_MSG_GAI
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.ENFORCE_CROSS_USER_MSG_GPI
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.PACKAGE_MANAGER_SERVICE_CLASS

abstract class PmsHookTarget29N30 : PmsHookTargetBase() {

    override fun load() {
        hooker.apply {
            hookBefore(
                PACKAGE_MANAGER_SERVICE_CLASS,
                "getPackageInfoInternal",
            ) { methodName, frame, hookData ->
                val userId = frame.getArgument(5) as? Int ?: 0
                if (!isUserExists(userId)) {
                    hookData.result = null
                    return@hookBefore
                }
                val flags = frame.getArgument(3) as? Int ?: 0
                val valid = enforceCrossUserPermissionNoThrow(
                    getObjectField(frame.thisObject, "mPermissionManager")!!,
                    userId, ENFORCE_CROSS_USER_MSG_GPI, hookData,
                    (flags.toLong() and 0x400000L) != 0L,
                    false,
                )
                if (!valid) {
                    return@hookBefore
                }

                applyPackageHiding(
                    methodName,
                    hookData,
                    { frame.getArgument(4) as? Int },
                    { frame.getArgument(1) as? String },
                    ::getPackagesForUidLocal,
                    null,
                )
            }

            hookBefore(
                PACKAGE_MANAGER_SERVICE_CLASS,
                "getApplicationInfoInternal",
            ) { methodName, frame, hookData ->
                val userId = frame.getArgument(4) as? Int ?: 0
                if (!isUserExists(userId)) {
                    hookData.result = null
                    return@hookBefore
                }
                val flags = frame.getArgument(2) as? Int ?: 0
                val valid = enforceCrossUserPermissionNoThrow(
                    getObjectField(frame.thisObject, "mPermissionManager")!!,
                    userId, ENFORCE_CROSS_USER_MSG_GAI, hookData,
                    (flags.toLong() and 0x400000L) != 0L,
                    true,
                )
                if (!valid) {
                    return@hookBefore
                }

                applyPackageHiding(
                    methodName,
                    hookData,
                    { frame.getArgument(3) as? Int },
                    { frame.getArgument(1) as? String },
                    ::getPackagesForUidLocal,
                    null,
                )
            }

            hookBefore(
                PACKAGE_MANAGER_SERVICE_CLASS,
                "getNameForUid",
            ) { methodName, frame, hookData ->
                applyPackageHiding(
                    methodName,
                    hookData,
                    { Binder.getCallingUid() },
                    {
                        getPackagesForUidLocal(
                            frame.getArgument(1) as Int).firstOrNull()
                    },
                    ::getPackagesForUidLocal,
                    null,
                )
            }

            @Suppress("UNCHECKED_CAST")
            hookBefore(
                PACKAGE_MANAGER_SERVICE_CLASS,
                "getPreferredActivities",
            ) { methodName, frame, hookData ->
                val caller = getPackagesForUidLocal().firstOrNull {
                    service.isHookEnabled(it)
                } ?: return@hookBefore

                val target = frame.getArgument(3) as? String
                if (target == null) { // query for all packages
                    val outFilters = frame.getArgument(1) as? MutableList<IntentFilter>
                    val outActivities = frame.getArgument(2) as? MutableList<ComponentName>
                    var filteredEntryCount = 0

                    synchronized(getLock(frame.thisObject)) {
                        val it = getPreferredActivities(getCallingUser()) ?: return@hookBefore
                        while (it.hasNext()) {
                            val pa = it.next() as? IntentFilter ?: continue
                            val component = getPreferredComponentName(pa) ?: continue
                            if (service.shouldHide(caller, component.packageName)) {
                                filteredEntryCount++
                                continue
                            }

                            outFilters?.add(IntentFilter(pa))
                            outActivities?.add(component)
                        }
                    }

                    if (filteredEntryCount > 0)
                        service.increasePMFilterCount(caller, filteredEntryCount)

                    logD(TAG) { "@$methodName caller: $caller, target: $target" }
                    hookData.result = 0
                    val last = lastFilteredApp.getAndSet(caller)
                    if (last != caller) logI(TAG) { "@$methodName: query from $caller" }
                } else if (service.shouldHide(caller, target)) { // query for specific package
                    logD(TAG) { "@$methodName caller: $caller, target: $target" }
                    hookData.result = 0 // AOSP returns 0 on Android 10 and 11
                    val last = lastFilteredApp.getAndSet(caller)
                    if (last != caller) logI(TAG) { "@$methodName: query from $caller" }
                    service.increasePMFilterCount(caller)
                }
            }
        }
    }

    @Volatile
    private var mLock: Any? = null

    private fun getLock(obj: Any): Any {
        if (mLock == null) {
            mLock = runCatching { getObjectField(obj, "mLock") }.getOrNull()
                ?: getObjectField(obj, "mPackages")
        }

        return mLock!!
    }

    private val paClazz by lazy {
        @SuppressLint("PrivateApi")
        SystemServerHook.classLoader.loadClass("com.android.server.pm.PreferredActivity")
    }

    private val mPrefField by lazy {
        paClazz.getDeclaredField("mPref").apply {
            isAccessible = true
        }
    }

    private val mComponentField by lazy {
        mPrefField.type.getDeclaredField("mComponent").apply {
            isAccessible = true
        }
    }

    private fun getPreferredComponentName(pa: Any): ComponentName? {
        val mPref = mPrefField.get(pa) ?: return null

        return mComponentField.get(mPref) as? ComponentName
    }
}
