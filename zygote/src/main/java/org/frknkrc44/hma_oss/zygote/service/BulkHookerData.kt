package org.frknkrc44.hma_oss.zygote.service

import com.v7878.unsafe.invoke.EmulatedStackFrame
import com.v7878.vmtools.HookTransformer

/**
 * This is heart of all hooks, keeps the hooks' state.
 *
 * sharedData is only allocated while using hookBeforeNAfter, do not try to access it on others
 */
class HookData(initialValue: Any? = null, val sharedData: MutableMap<String, Any?>? = null) {
    var replace: Boolean = false
        private set

    var skipAfter: Boolean = false
        private set

    var result: Any? = initialValue
        set(newValue) {
            field = newValue
            replace = true
        }

    var throwable: Throwable? = null

    fun doSkipAfter() {
        skipAfter = true
    }
}

data class HookElement(
    val impl: HookTransformer,
    val methodName: String,
    val argumentCount: Int = -1,
) {
    var hookFinished: Boolean = false
}

fun interface HookCallback {
    fun onHook(methodName: String, frame: EmulatedStackFrame, hookData: HookData)
}
