package org.frknkrc44.hma_oss.zygote.hook

import android.content.ComponentName
import android.os.Build
import com.v7878.unsafe.Reflection.getDeclaredMethods
import com.v7878.unsafe.invoke.EmulatedStackFrame
import org.frknkrc44.hma_oss.zygote.service.HookData
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getArgument
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getObjectField
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.BROADCAST_PROCESS_QUEUE_CLASS
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.BROADCAST_QUEUE_CLASS
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.BROADCAST_QUEUE_IMPL_CLASS
import java.lang.reflect.Method

class BroadcastHook : IFrameworkHook {
    override val TAG = "BroadcastHook"

    private val modernHooks = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

    @Volatile
    private var setDeliveryStateMethod: Method? = null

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
