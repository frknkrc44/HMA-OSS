package org.frknkrc44.hma_oss.zygote.service

import com.v7878.vmtools.HookTransformer

class HookData(initialValue: Any? = null) {
    var replace: Boolean = false
        private set

    val sharedData = mutableMapOf<String, Any?>()

    var result: Any? = initialValue
        set(newValue) {
            field = newValue
            replace = true
        }

    var throwable: Throwable? = null
}

data class HookElement(
    val impl: HookTransformer,
    val methodName: String,
    val argumentCount: Int = -1,
) {
    var hookFinished: Boolean = false
}
