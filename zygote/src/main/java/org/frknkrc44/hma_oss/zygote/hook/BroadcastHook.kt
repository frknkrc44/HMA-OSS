package org.frknkrc44.hma_oss.zygote.hook

import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.provider.Settings
import com.v7878.unsafe.Reflection.getDeclaredMethods
import com.v7878.unsafe.invoke.EmulatedStackFrame
import icu.nullptr.hidemyapplist.common.Constants
import org.frknkrc44.hma_oss.zygote.service.HookData
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getArgument
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getIntField
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getObjectField
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.setArgument
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.thisObject
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.ACTIVITY_MANAGER_SERVICE_CLASS
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.BROADCAST_PROCESS_QUEUE_CLASS
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.BROADCAST_QUEUE_CLASS
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.BROADCAST_QUEUE_IMPL_CLASS
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.BROADCAST_RECORD_CLASS
import java.lang.reflect.Method

class BroadcastHook : IFrameworkHook {
    override val TAG = "BroadcastHook"

    private companion object {
        const val ACTION_USB_STATE = "android.hardware.usb.action.USB_STATE"
        const val USB_FUNCTION_ADB = "adb"
    }

    private val modernHooks = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

    @Volatile
    private var setDeliveryStateMethod: Method? = null

    @Volatile
    private var getReceiverUidMethod: Method? = null

    override fun load() {
        hooker.apply {
            if (modernHooks) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN ||
                    // I confirmed that Google removed it in 17 QPR1
                    Build.VERSION.SDK_INT_FULL < Build.VERSION_CODES_FULL.CINNAMON_BUN_1) {
                    hookBefore(
                        BROADCAST_PROCESS_QUEUE_CLASS,
                        "enqueueOutgoingBroadcast",
                        hook = ::enqueueBroadcastLocked,
                    )
                }

                hookBefore(
                    BROADCAST_PROCESS_QUEUE_CLASS,
                    "enqueueOrReplaceBroadcast",
                    hook = ::enqueueBroadcastLocked,
                )
            } else {
                val targetClass = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    BROADCAST_QUEUE_CLASS
                } else {
                    BROADCAST_QUEUE_IMPL_CLASS
                }

                hookBefore(
                    targetClass,
                    "enqueueParallelBroadcastLocked",
                    hook = ::enqueueBroadcastLocked,
                )

                hookBefore(
                    targetClass,
                    "enqueueOrderedBroadcastLocked",
                    hook = ::enqueueBroadcastLocked,
                )
            }

            // Sanitize sticky USB_STATE Intent returned by registerReceiver*(null/receiver, filter)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                hookAfter(
                    ACTIVITY_MANAGER_SERVICE_CLASS,
                    "registerReceiverWithFeature",
                    hook = ::sanitizeStickyUsbStateReturn,
                )
            } else {
                hookAfter(
                    ACTIVITY_MANAGER_SERVICE_CLASS,
                    "registerReceiver",
                    hook = ::sanitizeStickyUsbStateReturn,
                )
            }

            // Sanitize USB_STATE Intent delivered to registered BroadcastReceivers (initialSticky & live updates)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                hookAfter(
                    BROADCAST_RECORD_CLASS,
                    "getReceiverIntent",
                    1,
                    hook = ::sanitizeUsbStateReceiverIntent,
                )
                if (!isHookAvailable(BROADCAST_RECORD_CLASS, "getReceiverIntent")) {
                    hookBefore(
                        BROADCAST_QUEUE_CLASS,
                        "performReceiveLocked",
                        hook = ::sanitizeLegacyUsbStateDelivery,
                    )
                }
            } else {
                hookBefore(
                    BROADCAST_QUEUE_CLASS,
                    "performReceiveLocked",
                    hook = ::sanitizeLegacyUsbStateDelivery,
                )
            }
        }
    }

    private fun enqueueBroadcastLocked(
        methodName: String,
        frame: EmulatedStackFrame,
        @Suppress("unused") hookData: HookData,
    ) {
        val record = frame.getArgument(1) ?: return
        val caller = getObjectField(record, "callerPackage") as? String ?: return
        val component = getObjectField(record, "targetComp") as? ComponentName ?: return
        val targetApp = component.packageName
        val receivers = runCatching {
            getObjectField(record, "receivers") as? List<*>
        }.getOrNull()

        // ignore the broadcasts for replacement if they have no receivers
        if (receivers.isNullOrEmpty()) return

        if (service.shouldHideActivityLaunch(caller, targetApp)) {
            logD(TAG) { "@$methodName: insecure query from $caller, target: $component" }

            if (modernHooks) {
                for (i in receivers.indices) skipDelivery(record, i)
            } else {
                (receivers as MutableList<*>).clear()
            }

            service.increaseALFilterCount(caller)
        }
    }

    private fun sanitizeStickyUsbStateReturn(
        methodName: String,
        @Suppress("unused") frame: EmulatedStackFrame,
        hookData: HookData,
    ) {
        val intent = hookData.result as? Intent ?: return
        if (!isUsbStateWithAdb(intent)) return

        val caller = getPackagesForUidLocal().firstOrNull { shouldHideUsbAdb(it) } ?: return
        logD(TAG) { "@$methodName: stripping adb extra from sticky USB_STATE intent for $caller" }

        hookData.result = stripUsbAdbExtra(intent)
        service.increaseSettingsFilterCount(caller)
    }

    private fun sanitizeUsbStateReceiverIntent(
        methodName: String,
        frame: EmulatedStackFrame,
        hookData: HookData,
    ) {
        val intent = hookData.result as? Intent ?: return
        if (!isUsbStateWithAdb(intent)) return

        val receiver = frame.getArgument(1) ?: return
        val uid = resolveReceiverUid(frame.thisObject.javaClass, receiver)
        if (uid < 0) return

        val caller = getPackagesForUidLocal(uid).firstOrNull { shouldHideUsbAdb(it) } ?: return
        logD(TAG) { "@$methodName: stripping adb extra from delivered USB_STATE intent for $caller" }

        hookData.result = stripUsbAdbExtra(intent)
        service.increaseSettingsFilterCount(caller)
    }

    private fun sanitizeLegacyUsbStateDelivery(
        methodName: String,
        frame: EmulatedStackFrame,
        @Suppress("unused") hookData: HookData,
    ) {
        if (frame.type().parameterCount() <= 3) return
        val intent = frame.getArgument(3) as? Intent ?: return
        if (!isUsbStateWithAdb(intent)) return

        val app = frame.getArgument(1) ?: return
        val uid = runCatching { getIntField(app, "uid") }.getOrDefault(-1)
        if (uid < 0) return

        val caller = getPackagesForUidLocal(uid).firstOrNull { shouldHideUsbAdb(it) } ?: return
        logD(TAG) { "@$methodName: stripping adb extra from delivered USB_STATE intent for $caller" }

        frame.setArgument(3, stripUsbAdbExtra(intent))
        service.increaseSettingsFilterCount(caller)
    }

    private fun isUsbStateWithAdb(intent: Intent): Boolean {
        return intent.action == ACTION_USB_STATE && intent.getBooleanExtra(USB_FUNCTION_ADB, false)
    }

    private fun stripUsbAdbExtra(original: Intent): Intent {
        return Intent(original).apply {
            removeExtra(USB_FUNCTION_ADB)
        }
    }

    private fun shouldHideUsbAdb(caller: String): Boolean {
        if (!service.isAnySettingsReplacementsEnabled(caller)) return false

        val globalRepl = service.getSpoofedSetting(
            caller,
            Settings.Global.ADB_ENABLED,
            Constants.SETTINGS_GLOBAL,
        )
        if (globalRepl != null) {
            return globalRepl.value == null || globalRepl.value == "0"
        }

        val secureRepl = service.getSpoofedSetting(
            caller,
            Settings.Global.ADB_ENABLED,
            Constants.SETTINGS_SECURE,
        )
        if (secureRepl != null) {
            return secureRepl.value == null || secureRepl.value == "0"
        }

        return false
    }

    private fun resolveReceiverUid(recordClass: Class<*>, receiver: Any): Int {
        val method = getReceiverUidMethod ?: getDeclaredMethods(recordClass).firstOrNull {
            it.name == "getReceiverUid" && it.parameterCount == 1
        }?.apply {
            isAccessible = true
        }?.also {
            getReceiverUidMethod = it
        } ?: return -1

        return runCatching {
            method.invoke(null, receiver) as? Int ?: -1
        }.getOrDefault(-1)
    }

    private fun skipDelivery(record: Any, index: Int) {
        if (setDeliveryStateMethod == null) {
            setDeliveryStateMethod = getDeclaredMethods(record.javaClass).firstOrNull {
                it.name == "setDeliveryState"
            }
            setDeliveryStateMethod?.isAccessible = true
        }

        val retValue: Array<Any> = when (setDeliveryStateMethod?.parameterCount ?: 0) {
            3 -> arrayOf(index, 2, "sender policy")
            4 -> arrayOf(index, 2, "sender policy", -1)
            else -> return
        }

        setDeliveryStateMethod?.invoke(record, *retValue)
    }
}
