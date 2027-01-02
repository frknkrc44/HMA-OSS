package org.frknkrc44.hma_oss.zygote.util

import android.annotation.SuppressLint
import android.os.Build
import android.util.ArraySet
import android.util.SparseArray
import com.v7878.unsafe.Reflection.unreflect
import icu.nullptr.hidemyapplist.common.Constants.sharedUsersShouldNotHide
import icu.nullptr.hidemyapplist.common.Utils.getAppIdFromCallingUid
import org.frknkrc44.hma_oss.zygote.service.SystemServerHook
import org.frknkrc44.hma_oss.zygote.service.UserService.service
import org.frknkrc44.hma_oss.zygote.util.Logcat.logE
import org.frknkrc44.hma_oss.zygote.util.Logcat.logW
import org.frknkrc44.hma_oss.zygote.util.ServiceUtils.binderLocalScope
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.findField
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.COMPUTER_ENGINE_CLASS
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.PACKAGE_MANAGER_SERVICE_CLASS
import java.lang.invoke.MethodHandle
import java.util.concurrent.ConcurrentHashMap

@SuppressLint("PrivateApi")
object PackageSettingsUtils {
    const val TAG = "PackageSettingsUtils"

    val systemPackagesShouldNotHide by lazy {
        mutableSetOf<String>().apply {
            sharedUsersShouldNotHide.forEach { sharedUser ->
                addAll(resolvePackageNames(sharedUser))
            }
        }
    }

    fun resolvePackageNames(sharedUser: String) = binderLocalScope {
        runCatching {
            sharedUsers?.get(sharedUser)?.let {
                getPackageNames(it)
            }
        }.getOrNull() ?: emptyList()
    }

    fun getPackageName(packageSettings: Any?): String? {
        if (packageSettings == null) return null

        val accessor = packageNameAccessors.computeIfAbsent(packageSettings.javaClass) {
            resolvePackageNameAccessor(packageSettings.javaClass)
        }
        return runCatching { accessor(packageSettings) }.getOrNull()
    }

    fun getPackagesForUid(uid: Int): Array<String>? {
        val appId = getAppIdFromCallingUid(uid)
        val settings = settings ?: return null
        val sus = runCatching {
            resolveGetSettingLPrAccessor(settings)?.invoke(settings, appId)
        }.getOrNull() ?: return service?.pms?.getPackagesForUid(uid)

        val sharedPackages = runCatching { getPackages(sus) }.getOrNull()

        return sharedPackages?.mapNotNull { getPackageName(it) }?.toTypedArray()
            ?: getPackageName(sus)?.let { arrayOf(it) }
    }

    fun getPreferredActivities(userId: Int): Iterator<*>? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return null
        }

        val sett = settings ?: return null
        return mPrefActField.let { act ->
            act.isAccessible = true
            val mainList = act.get(sett) as? SparseArray<*> ?: return null
            val userList = mainList.get(userId) ?: return null
            userList.javaClass.getMethod("filterIterator").let { itr ->
                itr.isAccessible = true
                itr.invoke(userList) as? Iterator<*>
            }
        }
    }

    private val ceClazz by lazy {
        SystemServerHook.classLoader.loadClass(COMPUTER_ENGINE_CLASS)
    }

    private val pmsClazz by lazy {
        SystemServerHook.classLoader.loadClass(PACKAGE_MANAGER_SERVICE_CLASS)
    }

    private val settingsClazz by lazy {
        SystemServerHook.classLoader.loadClass("com.android.server.pm.Settings")
    }

    private val mPrefActField by lazy {
        settingsClazz.getDeclaredField("mPreferredActivities")
    }

    private val settings get(): Any? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            service?.pmn?.let {
                val pms = it.javaClass.getDeclaredField("mPm").apply { isAccessible = true }.get(it)

                val computer = pms.javaClass.getMethod("snapshotComputer").invoke(pms)
                val innerField = ceClazz.getDeclaredField("mSettings").apply {
                    isAccessible = true
                }.get(computer)

                try {
                    innerField.javaClass.getDeclaredField("mSettings").apply {
                        isAccessible = true
                    }.get(innerField)
                } catch(_: NoSuchFieldException) {
                    return innerField
                }
            }
        } else {
            service?.pms?.let {
                pmsClazz.getDeclaredField("mSettings").apply {
                    isAccessible = true
                }.get(it)
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private val sharedUsers get() = settings?.let {
        it.javaClass.getDeclaredField("mSharedUsers")
            .apply { isAccessible = true }.get(it) as? Map<String, *>
    }

    private fun getPackages(sus: Any): ArraySet<*>? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            sus.javaClass.getDeclaredMethod("getPackageStates").invoke(sus)
        } else {
            sus.javaClass.getDeclaredField("packages").apply { isAccessible = true }.get(sus)
        } as? ArraySet<*>
    }

    private fun getPackageNames(sus: Any) = getPackages(sus)?.mapNotNull {
        getPackageName(it)
    }

    private val packageNameAccessors = ConcurrentHashMap<Class<*>, (Any) -> String?>()

    private fun resolvePackageNameAccessor(clazz: Class<*>): (Any) -> String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val handle = runCatching {
                unreflect(clazz.getMethod("getPackageName"))
            }.getOrNull()

            if (handle != null) {
                return { handle.invoke(it) as? String }
            }

            logW(TAG) { "@resolvePackageNameAccessor: Cannot find the accessor, trying alt method" }
        }

        val name = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) "mName" else "name"
        val field = findField(clazz, name)?.takeIf { it.type == String::class.java }
        if (field != null) {
            return { field.get(it) as? String }
        }

        logE(TAG) { "@resolvePackageNameAccessor: Cannot find the accessor, all attempts failed" }
        return { null }
    }

    @Volatile
    private var getSettingLPrHandle: MethodHandle? = null

    @Volatile
    private var getSettingLPrResolved = false

    private fun resolveGetSettingLPrAccessor(settings: Any): MethodHandle? {
        if (getSettingLPrHandle == null) {
            synchronized(this) {
                try {
                    getSettingLPrHandle = settings.javaClass
                        .getMethod("getSettingLPr", Int::class.javaPrimitiveType)
                        .apply { isAccessible = true }
                        .let { unreflect(it) }
                } catch (cause: Throwable) {
                    if (!getSettingLPrResolved) {
                        logW(TAG, cause) { "@getSettingLPr: handler cannot be generated, using fallback" }
                    }
                } finally {
                    getSettingLPrResolved = true
                }
            }
        }

        return getSettingLPrHandle
    }
}
