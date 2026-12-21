package org.frknkrc44.hma_oss.zygote.hook

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Binder
import android.os.Build
import android.provider.Settings
import android.view.inputmethod.InputMethodInfo
import android.view.inputmethod.InputMethodManager
import android.view.inputmethod.InputMethodSubtype
import com.v7878.unsafe.invoke.EmulatedStackFrame
import icu.nullptr.hidemyapplist.common.Constants
import icu.nullptr.hidemyapplist.common.Utils.getCallingUser
import icu.nullptr.hidemyapplist.common.Utils.getPackageUidCompat
import icu.nullptr.hidemyapplist.common.settings_presets.InputMethodPreset
import icu.nullptr.hidemyapplist.common.settings_presets.ReplacementItem
import org.frknkrc44.hma_oss.zygote.service.HookData
import org.frknkrc44.hma_oss.zygote.util.ContextUtils.application
import org.frknkrc44.hma_oss.zygote.util.ContextUtils.packageManager
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.Logcat.logV
import org.frknkrc44.hma_oss.zygote.util.Logcat.logW
import org.frknkrc44.hma_oss.zygote.util.ServiceUtils.binderLocalScope
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.callStaticMethod
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.dumpArgs
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getArgument
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.returnType
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.GBOARD_CLASS_NAME
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.GBOARD_PACKAGE_NAME
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.IMM_IMPL_CLASS
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.IMM_SERVICE_CLASS
import java.util.Collections

class ImmHook : IFrameworkHook {
    override val TAG = "ImmHook"

    private companion object {
        val defaultReturn by lazy {
            InputMethodInfo(
                GBOARD_PACKAGE_NAME,
                GBOARD_CLASS_NAME,
                "Gboard",
                null,
            )
        }
    }

    fun getFakeInputMethodComponent(caller: String): ComponentName {
        val defaultInputMethod = service.getSpoofedSetting(
            caller,
            Settings.Secure.DEFAULT_INPUT_METHOD,
            Constants.SETTINGS_SECURE,
        )

        if (defaultInputMethod?.value != null) {
            val unflatten = ComponentName.unflattenFromString(defaultInputMethod.value!!)
            if (unflatten != null) {
                return unflatten
            }
        }

        return ComponentName(GBOARD_PACKAGE_NAME, GBOARD_CLASS_NAME)
    }

    fun getFakeInputMethodInfo(caller: String): InputMethodInfo {
        val component = getFakeInputMethodComponent(caller)

        return resolveIMInfo(component.packageName) ?: try {
            val appInfo = packageManager.getApplicationInfo(component.packageName, 0)

            InputMethodInfo(
                component.packageName,
                component.className,
                appInfo.loadLabel(packageManager),
                null,
            )
        } catch (_: Throwable) {
            if (component.packageName == GBOARD_PACKAGE_NAME) {
                defaultReturn
            } else {
                resolveIMInfo(GBOARD_PACKAGE_NAME) ?: defaultReturn
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    override fun load() {
        // OEMs (especially Samsung and Xiaomi) messes up whole framework code,
        // so nothing left except messing up this code
        hooker.apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                hookAfter(
                    arrayOf(IMM_SERVICE_CLASS, IMM_IMPL_CLASS),
                    arrayOf("getCurrentInputMethodInfoAsUser"),
                ) { methodName, frame, hookData ->
                    val callingApps = getPackagesForUidLocal()

                    val caller = callingApps.firstOrNull { callerIsSpoofed(it) }
                    if (caller != null) {
                        logD(TAG) { "@$methodName spoofed input method for $caller" }

                        val fakeIMInfo = getFakeInputMethodInfo(caller)
                        val userHandle = frame.getArgument(1) as Int
                        if (!isIMExists(fakeIMInfo.packageName, userHandle)) {
                            warnNotInstalledKeyboard(methodName, fakeIMInfo.packageName)
                        }

                        hookData.result = fakeIMInfo
                        service.increaseSettingsFilterCount(caller)
                    }
                }
            }

            hookAfter(
                arrayOf(IMM_SERVICE_CLASS),
                arrayOf("getInputMethodList", "getInputMethodListInternal"),
            ) { methodName, frame, hookData ->
                logD(TAG) { "@$methodName: hook init" }

                val args = frame.dumpArgs()
                val currentResult = hookData.result ?: return@hookAfter
                logD(TAG) { "@$methodName: Result: $currentResult Args: ${args.contentToString()}" }

                val callingUid = if (args.count { it is Int } > 2) {
                    args.lastOrNull { it is Int && it > 9999 } as? Int ?: return@hookAfter
                } else {
                    Binder.getCallingUid()
                }

                logD(TAG) { "@$methodName: Caller ID: $callingUid" }

                val returnType = frame.returnType
                if (returnType.simpleName == "InputMethodInfoSafeList") {
                    val inList = callStaticMethod(
                        currentResult.javaClass,
                        "extractFrom",
                        currentResult
                    ) as List<InputMethodInfo>

                    val newImmList = calculateReturnedInputMethodList(callingUid, inList)

                    hookData.result = returnType.getDeclaredMethod(
                        "create",
                        List::class.java,
                    ).apply { isAccessible = true }.invoke(null, newImmList)
                } else {
                    hookData.result = calculateReturnedInputMethodList(
                        callingUid, currentResult as List<InputMethodInfo>
                    )
                }
            }

            hookAfter(
                arrayOf(IMM_SERVICE_CLASS),
                arrayOf("getEnabledInputMethodList", "getEnabledInputMethodListInternal"),
            ) { methodName, frame, hookData ->
                val callingApps = getPackagesForUidLocal()

                val caller = callingApps.firstOrNull { callerIsSpoofed(it) }
                if (caller != null) {
                    logD(TAG) { "@$methodName: spoofed input method for $caller" }

                    val fakeIMInfo = getFakeInputMethodInfo(caller)
                    if (!isIMExists(fakeIMInfo.packageName)) {
                        warnNotInstalledKeyboard(methodName, fakeIMInfo.packageName)
                    }

                    listOf(fakeIMInfo).let { list ->
                        val returnType = frame.returnType
                        hookData.result =
                            if (returnType.simpleName == "InputMethodInfoSafeList") {
                                returnType.getDeclaredMethod(
                                    "create",
                                    List::class.java,
                                ).apply { isAccessible = true }.invoke(null, list)
                            } else {
                                list
                            }
                    }

                    service.increaseSettingsFilterCount(caller)
                }
            }

            hookBefore(
                arrayOf(IMM_SERVICE_CLASS, IMM_IMPL_CLASS),
                arrayOf("getCurrentInputMethodSubtype"),
            ) { methodName, frame, hookData ->
                subtypeHook(methodName, frame, hookData)
            }

            hookBefore(
                arrayOf(IMM_SERVICE_CLASS, IMM_IMPL_CLASS),
                arrayOf("getLastInputMethodSubtype"),
            ) { methodName, frame, hookData ->
                subtypeHook(methodName, frame, hookData)
            }

            hookAfter(
                arrayOf(IMM_SERVICE_CLASS, IMM_IMPL_CLASS),
                arrayOf(
                    "getEnabledInputMethodSubtypeListInternal",
                    "getEnabledInputMethodSubtypeList"
                )
            ) { methodName, frame, hookData ->
                val caller = getPackagesForUidLocal().firstOrNull {
                    callerIsSpoofed(it)
                } ?: return@hookAfter

                logD(TAG) { "@$methodName: spoofed input method subtype for $caller" }

                fun setReturn(list: List<InputMethodSubtype>) {
                    val returnType = frame.returnType
                    hookData.result = if (returnType.simpleName == "InputMethodSubtypeSafeList") {
                        returnType.getDeclaredMethod(
                            "create",
                            List::class.java,
                        ).apply { isAccessible = true }.invoke(null, list)
                    } else {
                        list
                    }
                }

                val imiId = frame.getArgument(1) as? String
                if (imiId == null) {
                    setReturn(Collections.emptyList())
                    return@hookAfter
                }

                val pkg = imiId.substringBefore('/')

                val enabledIMs = imManager?.enabledInputMethodList ?: emptyList()
                if (service.shouldHide(caller, pkg)) {
                    val list = mutableListOf<InputMethodSubtype>().apply {
                        enabledIMs.forEach {
                            for (i in 0 ..< it.subtypeCount) {
                                add(it.getSubtypeAt(i))
                            }
                        }
                    }
                    setReturn(list)

                    service.increaseSettingsFilterCount(caller)
                }
            }
        }
    }

    override fun handleSettings(
        caller: String,
        replacementItem: ReplacementItem
    ): ReplacementItem? {
        val fakeIMInfo = getFakeInputMethodInfo(caller)
        if (!isIMExists(fakeIMInfo.packageName)) {
            warnNotInstalledKeyboard("handleSettings", fakeIMInfo.packageName)
        }
        val enabled = runCatching {
            imManager?.getEnabledInputMethodSubtypeList(fakeIMInfo, true)
        }.getOrNull() ?: emptyList()

        when (replacementItem.name) {
            Settings.Secure.ENABLED_INPUT_METHODS -> {
                val sb = StringBuilder(fakeIMInfo.id).apply {
                    for (i in enabled.indices) {
                        append(';')
                        append(enabled[i].hashCode())
                    }
                }

                return ReplacementItem(
                    replacementItem.name,
                    sb.toString(),
                    replacementItem.database,
                )
            }
            Settings.Secure.SELECTED_INPUT_METHOD_SUBTYPE -> {
                val first = (enabled.firstOrNull()
                    ?: if (fakeIMInfo.subtypeCount > 0) {
                        fakeIMInfo.getSubtypeAt(0)
                    } else null)?.hashCode() ?: -1

                return ReplacementItem(
                    replacementItem.name,
                    first.toString(),
                    replacementItem.database,
                )
            }
            Constants.INPUT_METHODS_SUBTYPE_HISTORY -> {
                val first = (enabled.firstOrNull()
                    ?: if (fakeIMInfo.subtypeCount > 0) {
                        fakeIMInfo.getSubtypeAt(0)
                    } else null)?.hashCode() ?: -1

                return ReplacementItem(
                    replacementItem.name,
                    "${fakeIMInfo.id};$first",
                    replacementItem.database,
                )
            }
        }

        return null
    }

    private fun subtypeHook(
        methodName: String,
        frame: EmulatedStackFrame,
        hookData: HookData,
    ) {
        val userId = frame.getArgument(1) as? Int ?: 0
        if (userId != getCallingUser()) return

        val callingApps = getPackagesForUidLocal()

        val caller = callingApps.firstOrNull { callerIsSpoofed(it) }
        if (caller != null) {
            logD(TAG) { "@$methodName: spoofed input method subtype for ${callingApps.contentToString()}" }

            val fakeIMInfo = getFakeInputMethodInfo(caller)
            val enabled = runCatching {
                imManager?.getEnabledInputMethodSubtypeList(fakeIMInfo, true)
            }.getOrNull()

            hookData.result = enabled?.firstOrNull()
                ?: if (fakeIMInfo.subtypeCount > 0) fakeIMInfo.getSubtypeAt(0) else null

            service.increaseSettingsFilterCount(caller)
        }
    }

    private fun calculateReturnedInputMethodList(
        callingUid: Int,
        inList: List<InputMethodInfo>
    ): List<InputMethodInfo> {
        logV(TAG) { "@getInputMethodList*calculator: $callingUid - Current: ${inList.map { it.component }}" }

        val caller = getPackagesForUidLocal(callingUid)
            .firstOrNull { callerIsSpoofed(it) } ?: return inList

        logD(TAG) { "@getInputMethodList: spoofed input method for $caller" }

        val calculatedList = inList.filterNot { imInfo ->
            service.shouldHide(caller, imInfo.packageName)
        }

        logV(TAG) { "@getInputMethodList*calculator: $callingUid - Calculated: ${calculatedList.map { it.component }}" }

        val fakeIMInfo = getFakeInputMethodInfo(caller)
        val imExists = isIMExists(fakeIMInfo.packageName)
        val calcListHasIM = calculatedList.any { it.packageName == fakeIMInfo.packageName }
        if (!(imExists && calcListHasIM)) {
            if (!imExists) {
                warnNotInstalledKeyboard("getInputMethodList*calculator", fakeIMInfo.packageName)
            }

            if (!calcListHasIM) {
                return (calculatedList + fakeIMInfo).sortedWith { info1, info2 ->
                    info1.packageName.compareTo(info2.packageName)
                }
            }
        }

        return calculatedList
    }

    private fun isIMExists(packageName: String, userId: Int = getCallingUser()): Boolean {
        return packageName in systemApps || binderLocalScope {
            pms.getPackageUidCompat(packageName, PackageManager.MATCH_ALL.toLong(), userId) >= 0
        }
    }

    private fun warnNotInstalledKeyboard(methodName: String, packageName: String) {
        logW(TAG) { "@$methodName: PROBABLY spoofing for a not installed/enabled keyboard, please install and enable $packageName or spoof for another keyboard by using settings templates to reduce detections. Do not care this message if you are sure the keyboard is installed correctly." }
    }

    private fun resolveIMInfo(packageName: String): InputMethodInfo? = binderLocalScope {
        imManager?.inputMethodList?.firstOrNull { it.packageName == packageName }.apply {
            if (this == null) {
                warnNotInstalledKeyboard("resolveIMInfo", packageName)
            }
        }
    }

    private val imManager by lazy {
        application.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
    }

    private fun callerIsSpoofed(caller: String) =
        getEnabledSettingsPresets(caller).contains(InputMethodPreset.NAME)
}
