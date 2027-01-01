package org.frknkrc44.hma_oss.zygote.util

import android.annotation.SuppressLint
import android.os.Binder
import android.os.Build
import com.v7878.unsafe.Reflection.getDeclaredMethods
import com.v7878.unsafe.Reflection.unreflect
import org.frknkrc44.hma_oss.zygote.service.HookData
import org.frknkrc44.hma_oss.zygote.service.SystemServerHook
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.COMPUTER_ENGINE_CLASS
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.PERMISSION_MANAGER_SERVICE_IMPL_CLASS
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.PMS_COMPUTER_TRACKER_CLASS

@SuppressLint("PrivateApi")
object CrossUserUtils {
    fun enforceCrossUserPermissionNoThrow(
        computer: Any,
        userId: Int,
        message: String,
        hookData: HookData,
        requirePermissionWhenSameUser: Boolean,
        callingUid: Int = Binder.getCallingUid(),
    ): Boolean {
        return try {
            enforceCrossUserPermission(
                computer,
                userId,
                message,
                requirePermissionWhenSameUser,
                callingUid,
            )
            true
        } catch (cause: SecurityException) {
            hookData.throwable = cause
            false
        }
    }

    private fun enforceCrossUserPermission(
        computer: Any,
        userId: Int,
        message: String,
        requirePermissionWhenSameUser: Boolean,
        callingUid: Int = Binder.getCallingUid(),
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            enforceCrossUserPermissionMethodTarget33.let {
                // maybe 17 QPR2+, but unknown since Google didn't share 17 QPR1 source code
                if (it.type().parameterType(3) == Int::class.java) {
                    it.invoke(
                        computer,
                        Binder.getCallingPid(),
                        callingUid,
                        userId,
                        false,
                        false,
                        requirePermissionWhenSameUser,
                        message,
                    )
                } else {
                    it.invoke(
                        computer,
                        callingUid,
                        userId,
                        false,
                        false,
                        requirePermissionWhenSameUser,
                        message,
                    )
                }
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            enforceCrossUserPermissionMethodTarget31.invoke(
                computer,
                callingUid,
                userId,
                false,
                false,
                requirePermissionWhenSameUser,
                message,
            )
        } else {
            enforceCrossUserPermissionMethodTarget29.invoke(
                computer,
                callingUid,
                userId,
                false,
                false,
                requirePermissionWhenSameUser,
                message,
            )
        }
    }

    private val enforceCrossUserPermissionMethodTarget29 by lazy {
        SystemServerHook.classLoader.loadClass(PERMISSION_MANAGER_SERVICE_IMPL_CLASS).let {
            val method = getDeclaredMethods(it).first { method ->
                method.name == "enforceCrossUserPermission" && method.parameterCount == 6
            }

            unreflect(method)
        }
    }

    private val enforceCrossUserPermissionMethodTarget31 by lazy {
        SystemServerHook.classLoader.loadClass(PMS_COMPUTER_TRACKER_CLASS).let { clazz ->
            val method = getDeclaredMethods(clazz).first { method ->
                method.name == "enforceCrossUserPermission" && method.parameterCount == 6
            }

            unreflect(method)
        }
    }

    private val enforceCrossUserPermissionMethodTarget33 by lazy {
        SystemServerHook.classLoader.loadClass(COMPUTER_ENGINE_CLASS).let { clazz ->
            val method = getDeclaredMethods(clazz).first { method ->
                method.name == "enforceCrossUserPermission" && method.parameterCount >= 6
            }

            unreflect(method)
        }
    }
}
