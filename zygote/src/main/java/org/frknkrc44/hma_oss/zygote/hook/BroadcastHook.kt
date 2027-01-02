package org.frknkrc44.hma_oss.zygote.hook

import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.os.Build
import android.provider.Settings
import com.v7878.unsafe.Reflection.getDeclaredMethods
import com.v7878.unsafe.invoke.EmulatedStackFrame
import icu.nullptr.hidemyapplist.common.Constants
import org.frknkrc44.hma_oss.zygote.service.HookData
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.ServiceUtils.binderLocalScope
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
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.BROADCAST_STICKY_CACHE_CLASS
import java.lang.ref.WeakReference
import java.lang.reflect.Method

class BroadcastHook : IFrameworkHook {
    override val TAG = "BroadcastHook"

    companion object {
        private const val ACTION_USB_STATE = "android.hardware.usb.action.USB_STATE"
        private const val USB_FUNCTION_ADB = "adb"

        @Volatile
        private var invalidateStickyCacheMethod: Method? = null

        @Volatile
        private var invalidateStickyCacheResolved = false

        fun invalidateUsbStateStickyCache() {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return

            val method = invalidateStickyCacheMethod ?: synchronized(this) {
                invalidateStickyCacheMethod ?: if (invalidateStickyCacheResolved) {
                    null
                } else {
                    invalidateStickyCacheResolved = true
                    runCatching {
                        Class.forName(BROADCAST_STICKY_CACHE_CLASS)
                            .getDeclaredMethod("invalidateCache", String::class.java)
                            .apply { isAccessible = true }
                    }.getOrNull()?.also {
                        invalidateStickyCacheMethod = it
                    }
                }
            } ?: return

            binderLocalScope {
                runCatching { method.invoke(null, ACTION_USB_STATE) }
            }
        }
    }

    private class DeliveryPair(
        val record: WeakReference<Any>,
        val receiver: WeakReference<Any>,
    )

    private val modernHooks = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

    @Volatile
    private var setDeliveryStateMethod: Method? = null

    @Volatile
    private var getReceiverUidMethod: Method? = null

    private val lastCountedDelivery = ThreadLocal<DeliveryPair>()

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
                if (Build.VERSION.SDK_INT == Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    // Android 14 retains legacy BroadcastQueueImpl alongside BroadcastQueueModernImpl
                    hookBefore(
                        BROADCAST_QUEUE_IMPL_CLASS,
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
        frame: EmulatedStackFrame,
        hookData: HookData,
    ) {
        val intent = hookData.result as? Intent ?: return
        if (!isUsbStateWithAdb(intent)) return

        val preferredPackage = if (frame.type().parameterCount() > 2) {
            frame.getArgument(2) as? String
        } else {
            null
        }
        val caller = resolveTargetCaller(getPackagesForUidLocal(), preferredPackage) ?: return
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

        val record = frame.thisObject
        val receiver = frame.getArgument(1) ?: return
        val uid = resolveReceiverUid(record.javaClass, receiver)
        if (uid < 0) return

        val preferredPackage = resolveReceiverPackageName(receiver)
        val caller = resolveTargetCaller(getPackagesForUidLocal(uid), preferredPackage) ?: return

        hookData.result = stripUsbAdbExtra(intent)
        if (shouldRecordReceiverDelivery(record, receiver)) {
            logD(TAG) { "@$methodName: stripping adb extra from delivered USB_STATE intent for $caller" }
            service.increaseSettingsFilterCount(caller)
        }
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

        val preferredPackage = runCatching {
            (getObjectField(app, "info") as? ApplicationInfo)?.packageName
        }.getOrNull()
        val caller = resolveTargetCaller(getPackagesForUidLocal(uid), preferredPackage) ?: return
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

    private fun resolveTargetCaller(
        callingPackages: Array<String>,
        preferredPackage: String?,
    ): String? {
        if (callingPackages.isEmpty()) return null
        if (preferredPackage != null && preferredPackage in callingPackages) {
            return if (shouldHideUsbAdb(preferredPackage)) preferredPackage else null
        }
        return callingPackages.firstOrNull { shouldHideUsbAdb(it) }
    }

    private fun shouldHideUsbAdb(caller: String): Boolean {
        if (!service.isAnySettingsReplacementsEnabled(caller)) return false

        val globalRepl = service.getSpoofedSetting(
            caller,
            Settings.Global.ADB_ENABLED,
            Constants.SETTINGS_GLOBAL,
        )
        if (globalRepl != null) {
            return isDisabledAdbValue(globalRepl.value)
        }

        val secureRepl = service.getSpoofedSetting(
            caller,
            Settings.Global.ADB_ENABLED,
            Constants.SETTINGS_SECURE,
        )
        if (secureRepl != null) {
            return isDisabledAdbValue(secureRepl.value)
        }

        return false
    }

    private fun isDisabledAdbValue(value: String?): Boolean {
        if (value.isNullOrBlank()) return true
        val trimmed = value.trim()
        return trimmed == "0" || trimmed.equals("false", ignoreCase = true)
    }

    private fun resolveReceiverPackageName(receiver: Any): String? {
        if (receiver is ResolveInfo) {
            return receiver.activityInfo?.packageName
        }
        return runCatching {
            getObjectField(receiver, "packageName") as? String
        }.getOrNull()
    }

    private fun resolveReceiverUid(recordClass: Class<*>, receiver: Any): Int {
        if (receiver is ResolveInfo) {
            return receiver.activityInfo?.applicationInfo?.uid ?: -1
        }

        val method = getReceiverUidMethod ?: getDeclaredMethods(recordClass).firstOrNull {
            it.name == "getReceiverUid" && it.parameterCount == 1
        }?.apply {
            isAccessible = true
        }?.also {
            getReceiverUidMethod = it
        }

        if (method != null) {
            val uid = runCatching {
                method.invoke(null, receiver) as? Int ?: -1
            }.getOrDefault(-1)
            if (uid >= 0) return uid
        }

        return runCatching {
            getIntField(receiver, "owningUid")
        }.getOrDefault(-1)
    }

    private fun shouldRecordReceiverDelivery(record: Any, receiver: Any): Boolean {
        val prev = lastCountedDelivery.get()
        if (prev != null && prev.record.get() === record && prev.receiver.get() === receiver) {
            return false
        }
        lastCountedDelivery.set(DeliveryPair(WeakReference(record), WeakReference(receiver)))
        return true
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
