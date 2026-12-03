package org.frknkrc44.hma_oss.zygote.service

import android.os.Build
import com.v7878.unsafe.Reflection
import com.v7878.unsafe.invoke.EmulatedStackFrame
import com.v7878.unsafe.invoke.EmulatedStackFrame.RETURN_VALUE_IDX
import com.v7878.unsafe.invoke.Transformers
import com.v7878.vmtools.HookTransformer
import com.v7878.vmtools.Hooks
import org.frknkrc44.hma_oss.zygote.ZygoteEntry
import org.frknkrc44.hma_oss.zygote.service.UserService.service
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.Logcat.logE
import org.frknkrc44.hma_oss.zygote.util.Logcat.logI
import org.frknkrc44.hma_oss.zygote.util.ServiceUtils
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.setReturnValue
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.CONSTRUCTOR_METHOD_NAME
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.PARAMETER_COUNT_UNKNOWN
import java.lang.invoke.MethodHandle
import java.lang.reflect.Executable
import java.util.concurrent.ConcurrentHashMap

class BulkHooker {
    var hooksWasCrashed = false

    internal val hooks = ConcurrentHashMap<String, MutableSet<HookElement>>()

    internal fun isHookAvailable(clazz: String, method: String) = findHookElement(clazz, method) != null

    private fun findHookElement(clazz: String, method: String) =
        hooks[clazz]?.firstOrNull { it.methodName == method }

    @PublishedApi
    internal fun addHook(clazz: String, methodName: String, argumentCount: Int, impl: HookTransformer) {
        val element = preAddHook(clazz, methodName, argumentCount, impl)

        if (element != null && applyHook(clazz, element)) {
            hooks.computeIfAbsent(clazz) { ConcurrentHashMap.newKeySet() }.add(element)
        } else if (!hooksWasCrashed) {
            logI(ZygoteEntry.TAG) { "Invalid hook removed: $clazz -> $methodName($argumentCount)" }
        }
    }

    @PublishedApi
    internal fun addHookOnMethod(executable: Executable, impl: HookTransformer) {
        val methodName = executable.name
        val clazz = executable.declaringClass.name
        val argumentCount = executable.parameterCount

        val element = preAddHook(clazz, methodName, argumentCount, impl)

        if (element != null && hookExecutable(executable, element)) {
            hooks.computeIfAbsent(clazz) { ConcurrentHashMap.newKeySet() }.add(element)
        } else if (!hooksWasCrashed) {
            logI(ZygoteEntry.TAG) { "Invalid hook removed: $clazz -> $methodName($argumentCount)" }
        }
    }

    private fun preAddHook(clazz: String, methodName: String, argumentCount: Int, impl: HookTransformer): HookElement? {
        val isConstructorHook = methodName == CONSTRUCTOR_METHOD_NAME
        if (isConstructorHook && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            logI(ZygoteEntry.TAG) { "Constructor hook removed for Android 12-: $clazz -> $methodName($argumentCount)" }
            return null
        }

        val config = service?.getConfig()
        val inDisabledHooks = config?.disabledHooks?.any {
            clazz == it.className &&
                    methodName == it.methodName &&
                    argumentCount == it.argumentCount
        }

        if (inDisabledHooks == true) {
            logI(ZygoteEntry.TAG) { "Disabled hook: $clazz -> $methodName($argumentCount)" }
            return null
        }

        return HookElement(
            impl = impl,
            methodName = methodName,
            argumentCount = argumentCount,
        )
    }

    inline fun hookBefore(
        clazzNames: Array<String>,
        methodNames: Array<String>,
        argumentCount: Int = PARAMETER_COUNT_UNKNOWN,
        crossinline hook: (methodName: String, frame: EmulatedStackFrame, hookData: HookData) -> Unit,
    ) = findAltMethod(clazzNames, methodNames, argumentCount)?.let { executable ->
        addHookOnMethod(executable) { original, frame ->
            val methodName = executable.name

            hookBeforeCommon(methodName, original, frame, hook)
        }
    }

    inline fun hookBefore(
        clazz: String,
        methodName: String,
        argumentCount: Int = PARAMETER_COUNT_UNKNOWN,
        crossinline hook: (methodName: String, frame: EmulatedStackFrame, hookData: HookData) -> Unit,
    ) = addHook(clazz, methodName, argumentCount) { original, frame ->
        hookBeforeCommon(methodName, original, frame, hook)
    }

    @PublishedApi
    internal inline fun hookBeforeCommon(
        methodName: String,
        original: MethodHandle,
        frame: EmulatedStackFrame,
        crossinline hook: (methodName: String, frame: EmulatedStackFrame, hookData: HookData) -> Unit,
    ) {
        val value = HookData()

        try {
            hook(methodName, frame, value)
        } catch (it: Throwable) {
            logE(ZygoteEntry.TAG, it) { it.message ?: "Unknown error on hook" }
        }

        if (!value.replace) {
            try {
                Transformers.invokeExactPlain(original, frame)
            } catch (it: Throwable) {
                logD(ZygoteEntry.TAG, it) { it.message ?: "Unknown error on original function" }
                value.throwable = it
            }
        }

        value.throwable?.let {
            ServiceUtils.clearStackTraces(it)

            throw it
        }

        if (value.replace) {
            frame.setReturnValue(value.result)
        }
    }

    inline fun hookAfter(
        clazzNames: Array<String>,
        methodNames: Array<String>,
        argumentCount: Int = PARAMETER_COUNT_UNKNOWN,
        handleAfterThrows: Boolean = false,
        crossinline hook: (methodName: String, frame: EmulatedStackFrame, hookData: HookData) -> Unit,
    ) = findAltMethod(clazzNames, methodNames, argumentCount)?.let { executable ->
        addHookOnMethod(executable) { original, frame ->
            val methodName = executable.name

            hookAfterCommon(methodName, handleAfterThrows, original, frame, hook)
        }
    }

    inline fun hookAfter(
        clazz: String,
        methodName: String,
        argumentCount: Int = PARAMETER_COUNT_UNKNOWN,
        handleAfterThrows: Boolean = false,
        crossinline hook: (methodName: String, frame: EmulatedStackFrame, hookData: HookData) -> Unit,
    ) = addHook(clazz, methodName, argumentCount) { original, frame ->
        hookAfterCommon(methodName, handleAfterThrows, original, frame, hook)
    }

    @PublishedApi
    internal inline fun hookAfterCommon(
        methodName: String,
        handleAfterThrows: Boolean = false,
        original: MethodHandle,
        frame: EmulatedStackFrame,
        crossinline hook: (methodName: String, frame: EmulatedStackFrame, hookData: HookData) -> Unit,
    ) {
        val value = HookData()

        try {
            Transformers.invokeExactPlain(original, frame)
        } catch (it: Throwable) {
            logD(ZygoteEntry.TAG, it) { it.message ?: "Unknown error on original function" }
            value.throwable = it
        }

        if (value.throwable == null) {
            value.result = frame.accessor().getValue(RETURN_VALUE_IDX)
        }

        if (handleAfterThrows || value.throwable == null) {
            try {
                hook(methodName, frame, value)
            } catch (it: Throwable) {
                logE(ZygoteEntry.TAG, it) { it.message ?: "Unknown error on hook" }
            }
        }

        value.throwable?.let {
            ServiceUtils.clearStackTraces(it)

            throw it
        }

        frame.setReturnValue(value.result)
    }

    inline fun hookBeforeNAfter(
        clazz: String,
        methodName: String,
        argumentCount: Int = PARAMETER_COUNT_UNKNOWN,
        handleAfterThrows: Boolean = false,
        crossinline hookBefore: (methodName: String, frame: EmulatedStackFrame, hookData: HookData) -> Unit,
        crossinline hookAfter: (methodName: String, frame: EmulatedStackFrame, hookData: HookData) -> Unit,
    ) = addHook(clazz, methodName, argumentCount) { original, frame ->
        val value = HookData()

        try {
            hookBefore(methodName, frame, value)
        } catch (it: Throwable) {
            logE(ZygoteEntry.TAG, it) { it.message ?: "Unknown error on hookBefore" }
        }

        if (!value.replace) {
            try {
                Transformers.invokeExactPlain(original, frame)
            } catch (it: Throwable) {
                logD(ZygoteEntry.TAG, it) { it.message ?: "Unknown error on original function" }
                value.throwable = it
            }
        }

        val valueComesFromReturn = value.throwable == null && !value.replace
        if (valueComesFromReturn) {
            value.result = frame.accessor().getValue(RETURN_VALUE_IDX)
        }

        if (handleAfterThrows || valueComesFromReturn) {
            try {
                hookAfter(methodName, frame, value)
            } catch (it: Throwable) {
                logE(ZygoteEntry.TAG, it) { it.message ?: "Unknown error on hookAfter" }
            }
        }

        value.throwable?.let {
            ServiceUtils.clearStackTraces(it)

            throw it
        }

        frame.setReturnValue(value.result)
    }

    private fun applyHook(clazz: String, element: HookElement): Boolean {
        // do not apply next hooks when the previous hook was crashed
        if (hooksWasCrashed) return false

        var curClazz = try {
            SystemServerHook.classLoader.loadClass(clazz)
        } catch (ex: ClassNotFoundException) {
            logE(ZygoteEntry.TAG, ex) { "Class $clazz not found" }
            return false
        }

        while (
            !element.hookFinished &&
            curClazz != null &&
            curClazz != Any::class.java
        ) {
            val executable = resolveExecutable(curClazz, element.methodName, element.argumentCount)
            if (hookExecutable(executable, element)) return true

            curClazz = curClazz.superclass
        }

        return element.hookFinished
    }

    private fun hookExecutable(executable: Executable?, element: HookElement): Boolean {
        // do not apply next hooks when null object received or the previous hook was crashed
        if (executable == null || hooksWasCrashed) return false

        logD(ZygoteEntry.TAG) { "Hooking on $executable" }

        try {
            Hooks.hook(
                executable, Hooks.EntryPointType.DIRECT,
                element.impl, Hooks.EntryPointType.DIRECT
            )
        } catch (e: Throwable) {
            logE(ZygoteEntry.TAG, e) {
                "Hook ${executable.declaringClass} -> ${element.methodName}(${element.argumentCount}) crashed!"
            }

            hooksWasCrashed = true

            return false
        }

        element.hookFinished = true
        return true
    }

    @PublishedApi
    internal fun findAltMethod(
        clazzNames: Array<String>,
        methodNames: Array<String>,
        argumentCount: Int = PARAMETER_COUNT_UNKNOWN,
    ): Executable? {
        for (clazz in clazzNames) {
            var curClazz = try {
                SystemServerHook.classLoader.loadClass(clazz)
            } catch (ex: ClassNotFoundException) {
                logD(ZygoteEntry.TAG, ex) { "Class $clazz not found" }
                continue
            }

            while (
                curClazz != null &&
                curClazz != Any::class.java
            ) {
                val method = methodNames.firstNotNullOfOrNull {
                    resolveExecutable(curClazz, it, argumentCount)
                }
                if (method != null) return method

                curClazz = curClazz.superclass
            }
        }

        logD(ZygoteEntry.TAG) {
            "Cannot find ${clazzNames.contentToString()} -> ${methodNames.contentToString()}($argumentCount)"
        }

        return null
    }

    private fun resolveExecutable(
        clazz: Class<*>?,
        methodName: String,
        argumentCount: Int = PARAMETER_COUNT_UNKNOWN,
    ): Executable? {
        val isConstructorHook = methodName == CONSTRUCTOR_METHOD_NAME

        return if (isConstructorHook) {
            Reflection.getDeclaredConstructors(clazz).firstOrNull {
                return@firstOrNull argumentCount < 0 || argumentCount == it.parameterCount
            }
        } else {
            Reflection.getDeclaredMethods(clazz).firstOrNull {
                return@firstOrNull methodName == it.name &&
                        (argumentCount < 0 || argumentCount == it.parameterCount)
            }
        }
    }
}
