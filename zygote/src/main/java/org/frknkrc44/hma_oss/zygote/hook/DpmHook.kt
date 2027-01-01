package org.frknkrc44.hma_oss.zygote.hook

import android.annotation.SuppressLint
import android.content.ComponentName
import android.os.Binder
import android.os.Build
import com.v7878.unsafe.Reflection.getDeclaredMethod
import com.v7878.unsafe.invoke.EmulatedStackFrame
import icu.nullptr.hidemyapplist.common.Constants
import org.frknkrc44.hma_oss.zygote.service.HookData
import org.frknkrc44.hma_oss.zygote.service.SystemServerHook
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.Logcat.logI
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getArgument
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.thisObject
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.DEVICE_POLICY_MANAGER_CLASS
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.DP_OWNERS_CLASS
import java.util.concurrent.atomic.AtomicReference

@SuppressLint("PrivateApi")
class DpmHook : IFrameworkHook {
    override val TAG = "DpmHook"

    private val lastDPMApp: AtomicReference<String?> = AtomicReference(null)

    private val getDeviceOwnerComponentMethod by lazy {
        getDeclaredMethod(
            SystemServerHook.classLoader.loadClass(DP_OWNERS_CLASS),
            "getDeviceOwnerComponent",
        ).apply { isAccessible = true }
    }

    private val getProfileOwnerComponentMethod by lazy {
        getDeclaredMethod(
            SystemServerHook.classLoader.loadClass(DP_OWNERS_CLASS),
            "getProfileOwnerComponent",
            Int::class.javaPrimitiveType,
        ).apply { isAccessible = true }
    }

    @Suppress("UNCHECKED_CAST")
    override fun load() {
        hooker.apply {
            hookAfter(
                DEVICE_POLICY_MANAGER_CLASS,
                "isAdminActive",
            ) { methodName, frame, hookData ->
                val result = frame.getArgument(1) as? ComponentName ?: return@hookAfter

                applyDPMPackageHiding(
                    methodName,
                    hookData,
                    false,
                ) { result.packageName }
            }

            hookAfter(
                DEVICE_POLICY_MANAGER_CLASS,
                "getActiveAdmins",
            ) { methodName, _, hookData ->
                val callingUid = Binder.getCallingUid()
                if (callingUid == Constants.UID_SYSTEM) return@hookAfter

                logD(TAG) { "@$methodName: query received from $callingUid" }

                val result = hookData.result as? List<ComponentName> ?: return@hookAfter

                val caller = dataHolder.findCallerByUid(callingUid)
                    ?: getPackagesForUidLocal(callingUid).firstOrNull {
                        service.isHookEnabled(it)
                    } ?: return@hookAfter

                val filtered = result.filter { !service.shouldHide(caller, it.packageName) }

                if (filtered.size != result.size) {
                    val amount = result.size - filtered.size
                    logD(TAG) { "@$methodName: $amount entries filtered for $callingUid ($caller)" }
                    val last = lastDPMApp.getAndSet(caller)
                    if (last != caller) logI(TAG) { "@$methodName: query from $caller" }
                    hookData.result = filtered.ifEmpty { null }
                    (result - filtered.toSet()).forEach {
                        dataHolder.putShouldHideUidCache(callingUid, caller, it.packageName)
                    }
                    service.increasePMFilterCount(caller, amount)
                }
            }

            hookAfter(
                DP_OWNERS_CLASS,
                "hasDeviceOwner",
            ) { _, frame, hookData ->
                hookData.result =
                    getDeviceOwnerComponentMethod.invoke(frame.thisObject) != null
            }

            hookAfter(
                DP_OWNERS_CLASS,
                "hasProfileOwner",
            ) { _, frame, hookData ->
                val userId = frame.getArgument(1) as? Int ?: return@hookAfter
                hookData.result =
                    getProfileOwnerComponentMethod.invoke(frame.thisObject, userId) != null
            }

            hookAfter(
                DP_OWNERS_CLASS,
                "getDeviceOwnerComponent",
                hook = ::applyOwnerComponentHiding,
            )

            hookAfter(
                DP_OWNERS_CLASS,
                "getProfileOwnerComponent",
                hook = ::applyOwnerComponentHiding,
            )

            hookAfter(
                DP_OWNERS_CLASS,
                "getDeviceOwnerPackageName",
                hook = ::applyOwnerPackageHiding,
            )

            hookAfter(
                DP_OWNERS_CLASS,
                "getProfileOwnerPackage",
                hook = ::applyOwnerPackageHiding,
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                hookBefore(
                    DEVICE_POLICY_MANAGER_CLASS,
                    "isPackageAllowedToAccessCalendarForUser",
                    2,
                ) { methodName, frame, hookData ->
                    applyDPMPackageHiding(
                        methodName,
                        hookData,
                        false,
                    ) { frame.getArgument(1) as? String }
                }
            }
        }
    }

    private fun applyOwnerPackageHiding(
        methodName: String,
        @Suppress("unused") frame: EmulatedStackFrame,
        hookData: HookData,
    ) = applyDPMPackageHiding(
        methodName,
        hookData
    ) { hookData.result as? String }

    private fun applyOwnerComponentHiding(
        methodName: String,
        @Suppress("unused") frame: EmulatedStackFrame,
        hookData: HookData,
    ) = applyDPMPackageHiding(
        methodName,
        hookData
    ) { (hookData.result as? ComponentName)?.packageName }

    private inline fun applyDPMPackageHiding(
        methodName: String,
        hookData: HookData,
        valueForHiding: Any? = null,
        getTargetApp: () -> String?,
    )  {
        val callingUid = Binder.getCallingUid()
        if (callingUid == Constants.UID_SYSTEM) return

        logD(TAG) { "@$methodName: query received from $callingUid" }

        val targetApp = getTargetApp() ?: return

        if (dataHolder.shouldHideFromUid(callingUid, targetApp) == true) {
            hookData.result = valueForHiding
            service.increasePMFilterCount(callingUid)
            logD(TAG) { "@$methodName caller cache: $callingUid, target: $targetApp" }
            return
        }

        val caller = getPackagesForUidLocal(callingUid).firstOrNull {
            service.shouldHide(it, targetApp)
        }

        if (caller != null) {
            logD(TAG) { "@$methodName: query filtered for $callingUid ($caller)" }
            val last = lastDPMApp.getAndSet(caller)
            if (last != caller) logI(TAG) { "@$methodName: query from $caller" }
            hookData.result = valueForHiding
            service.increasePMFilterCount(caller)
            dataHolder.putShouldHideUidCache(callingUid, caller, targetApp)
        }
    }
}
