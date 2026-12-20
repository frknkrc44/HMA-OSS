package org.frknkrc44.hma_oss.zygote.util

import android.os.Build
import android.util.ArraySet
import com.v7878.unsafe.Reflection
import icu.nullptr.hidemyapplist.common.Constants.sharedUsersShouldNotHide
import org.frknkrc44.hma_oss.zygote.service.UserService.service
import org.frknkrc44.hma_oss.zygote.util.Logcat.logE
import org.frknkrc44.hma_oss.zygote.util.Logcat.logW
import org.frknkrc44.hma_oss.zygote.util.ServiceUtils.binderLocalScope
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.findField
import java.util.concurrent.ConcurrentHashMap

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

    private val settings get(): Any? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            service?.pmn?.let {
                val pms = it.javaClass.getDeclaredField("mPm").apply { isAccessible = true }.get(it)

                val computer = pms.javaClass.getMethod("snapshotComputer").invoke(pms)
                val innerField = computer.javaClass.getDeclaredField("mSettings").apply {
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
                it.javaClass.getDeclaredField("mSettings").apply {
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
                Reflection.unreflect(clazz.getMethod("getPackageName"))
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
}
