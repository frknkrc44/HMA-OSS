package org.frknkrc44.hma_oss.zygote.util

import android.annotation.SuppressLint
import android.os.Binder
import android.os.Build
import com.v7878.unsafe.Reflection.getDeclaredMethods
import com.v7878.unsafe.Reflection.unreflect
import icu.nullptr.hidemyapplist.common.Utils.getUserFromCallingUid
import org.frknkrc44.hma_oss.zygote.service.HookData
import org.frknkrc44.hma_oss.zygote.service.SystemServerHook
import org.frknkrc44.hma_oss.zygote.util.ActivityManagerUtils.currentUser
import org.frknkrc44.hma_oss.zygote.util.ActivityManagerUtils.isCallerRecents
import org.frknkrc44.hma_oss.zygote.util.ServiceUtils.binderLocalScope
import org.frknkrc44.hma_oss.zygote.util.UserManagerUtils.isSameProfileGroup
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.COMPUTER_ENGINE_CLASS
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.PERMISSION_MANAGER_SERVICE_IMPL_CLASS
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.PMS_COMPUTER_TRACKER_CLASS

@SuppressLint("PrivateApi")
object CrossUserUtils {
    fun enforceCrossUserPermissionNoThrow(
        computer: Any,
        userId: Int,
        baseMessage: String,
        hookData: HookData,
        requirePermissionWhenSameUser: Boolean,
        skipWhenRecents: Boolean,
        callingUid: Int = Binder.getCallingUid(),
    ): Boolean {
        return try {
            enforceCrossUserPermission(
                computer,
                userId,
                baseMessage,
                requirePermissionWhenSameUser,
                skipWhenRecents,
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
        baseMessage: String,
        requirePermissionWhenSameUser: Boolean,
        skipWhenRecents: Boolean,
        callingUid: Int = Binder.getCallingUid(),
    ) {
        val recentsChild = if (requirePermissionWhenSameUser || skipWhenRecents)
            isRecentsAccessingChildProfiles(callingUid, userId) else false

        if (skipWhenRecents && recentsChild && !requirePermissionWhenSameUser) {
            return
        }

        val shouldRequirePermissionWhenSameUser =
            requirePermissionWhenSameUser && !recentsChild

        val message = if (requirePermissionWhenSameUser) {
            "MATCH_ANY_USER flag requires INTERACT_ACROSS_USERS permission"
        } else {
            baseMessage
        }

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
                        shouldRequirePermissionWhenSameUser,
                        message,
                    )
                } else {
                    it.invoke(
                        computer,
                        callingUid,
                        userId,
                        false,
                        false,
                        shouldRequirePermissionWhenSameUser,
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
                shouldRequirePermissionWhenSameUser,
                message,
            )
        } else {
            enforceCrossUserPermissionMethodTarget29.invoke(
                computer,
                callingUid,
                userId,
                false,
                false,
                shouldRequirePermissionWhenSameUser,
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

    private fun isRecentsAccessingChildProfiles(callingUid: Int, targetUserId: Int): Boolean {
        if (!isCallerRecents(callingUid)) return false
        return binderLocalScope {
            val callingUserId = getUserFromCallingUid(callingUid)
            if (currentUser?.id != callingUserId) return@binderLocalScope false
            isSameProfileGroup(callingUserId, targetUserId)
        }
    }
}
