package org.frknkrc44.hma_oss.zygote.util

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.UserInfo
import android.os.Build
import android.os.IUserManager
import com.v7878.unsafe.Reflection.getDeclaredMethods
import com.v7878.unsafe.Reflection.unreflect
import org.frknkrc44.hma_oss.zygote.service.SystemServerHook.classLoader
import org.frknkrc44.hma_oss.zygote.util.Logcat.logE
import org.frknkrc44.hma_oss.zygote.util.ServiceUtils.waitForService

@SuppressLint("PrivateApi")
object UserManagerUtils {
    private const val TAG = "UserManagerUtils"

    private val userService by lazy { waitForService(Context.USER_SERVICE) as IUserManager }

    private val localUsersService by lazy {
        val localServices = classLoader.loadClass("com.android.server.LocalServices")
        val getService = localServices.getMethod("getService", Class::class.java)
        val umiClazz = classLoader.loadClass(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                "com.android.server.pm.UserManagerInternal"
            } else {
                "android.os.UserManagerInternal"
            }
        )

        getService.invoke(null, umiClazz)
    }

    private val existsMethod by lazy {
        unreflect(
            localUsersService.javaClass.getMethod(
                "exists",
                Int::class.javaPrimitiveType,
            )
        )
    }

    private val getUsersInvocation by lazy {
        val method = getDeclaredMethods(IUserManager::class.java).first { it.name == "getUsers" }
        val args = Array(method.parameterCount) { false }

        Pair(method, args)
    }

    @Suppress("UNCHECKED_CAST")
    private val userList get(): List<UserInfo> {
        return getUsersInvocation.let { [method, args] ->
            method.invoke(userService, *args) as List<UserInfo>
        }
    }

    val userIds get(): IntArray {
        return try {
            val users = userList

            try {
                mutableSetOf<Int>().apply {
                    for (user in users) {
                        userService.getProfileIds(
                            user.id, false).forEach(::add)
                    }
                }.toIntArray()
            } catch (_: Throwable) {
                users.map { it.id }.toIntArray()
            }
        } catch (cause: Throwable) {
            logE(TAG, cause) { "getUserIds failed" }

            intArrayOf(0)
        }
    }

    fun isUserExists(userId: Int) = existsMethod.invoke(localUsersService, userId) as Boolean
}
