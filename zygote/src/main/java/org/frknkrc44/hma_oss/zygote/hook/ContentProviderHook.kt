package org.frknkrc44.hma_oss.zygote.hook

import android.annotation.SuppressLint
import android.content.AttributionSource
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import icu.nullptr.hidemyapplist.common.Constants
import icu.nullptr.hidemyapplist.common.Utils.startsWithMultiple
import org.frknkrc44.hma_oss.zygote.util.CollectionUtils.firstOrNullWithType
import org.frknkrc44.hma_oss.zygote.util.ContentProviderUtils.getOverriddenDatabaseName
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.ServiceUtils
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.dumpArgs
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.setArgument
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.CONTENT_PROVIDER_TRANSPORT_CLASS

class ContentProviderHook : IFrameworkHook {
    override val TAG = "ContentProviderHook"

    private companion object {
        // keys used between hook stages
        const val AUTHORITY_NAME = "settings"
        const val KEY_ID = "_id"
        const val KEY_NAME = "name"
        const val KEY_VALUE = "value"

        const val SHARED_DATA_CALLER = "caller"
        const val SHARED_DATA_DATABASE = "database"
        const val SHARED_DATA_ORIG_PROJ = "origProj"
        const val SHARED_DATA_METHOD = "method"

        val validDBs = arrayOf(
            Constants.SETTINGS_GLOBAL,
            Constants.SETTINGS_SECURE,
            Constants.SETTINGS_SYSTEM,
        )
    }

    @Suppress("UNCHECKED_CAST")
    override fun load() {
        hooker.apply {
            // This code is so messy that I AM barely able to handle
            hookBeforeNAfter(
                CONTENT_PROVIDER_TRANSPORT_CLASS,
                "query",
                hookBefore = hookBefore@{ _, frame, hookData ->
                    val args = frame.dumpArgs()
                    val caller = getCallingPackages(args).firstOrNull {
                        service.isAnySettingsReplacementsEnabled(it)
                    } ?: return@hookBefore hookData.doSkipAfter()

                    val uriIdx = args.indexOfFirst { it is Uri }
                    if (uriIdx < 0) return@hookBefore hookData.doSkipAfter()
                    val uri = args[uriIdx] as Uri

                    if (uri.authority != AUTHORITY_NAME) return@hookBefore hookData.doSkipAfter()

                    val segments = uri.pathSegments.ifEmpty { return@hookBefore hookData.doSkipAfter() }

                    val database = segments[0]
                    if (database !in validDBs) return@hookBefore hookData.doSkipAfter()

                    val projection = args[uriIdx + 1] as? Array<String>

                    val isNoKeysSpecified = projection.isNullOrEmpty()
                    val hasId = isNoKeysSpecified || KEY_ID in projection
                    val hasName = isNoKeysSpecified || KEY_NAME in projection
                    val hasValue = isNoKeysSpecified || KEY_VALUE in projection
                    if (!hasId && !hasName && !hasValue) {
                        logD(TAG) { "@spoofSettings QUERY-b invalid query: $caller" }

                        return@hookBefore hookData.doSkipAfter()
                    }

                    hookData.sharedData[SHARED_DATA_CALLER] = caller
                    hookData.sharedData[SHARED_DATA_DATABASE] = database
                    hookData.sharedData[SHARED_DATA_ORIG_PROJ] = if (isNoKeysSpecified) null else projection

                    logD(TAG) {
                        "@spoofSettings QUERY-b in $caller: $uri, ${projection.contentToString()}"
                    }

                    if (projection != null && (!hasName || !hasValue)) {
                        val cols = projection.toMutableList()

                        if (!hasName) cols += KEY_NAME
                        if (!hasValue) cols += KEY_VALUE

                        frame.setArgument(uriIdx + 1, cols.toTypedArray())
                    }
                },
                hookAfter = hookAfter@{ _, _, hookData ->
                    val result = hookData.result as? Cursor ?: return@hookAfter

                    val caller = hookData.sharedData[SHARED_DATA_CALLER] as String
                    val database = hookData.sharedData[SHARED_DATA_DATABASE] as String
                    val origProj = hookData.sharedData[SHARED_DATA_ORIG_PROJ] as? Array<String>
                        ?: Array(result.columnCount) { result.getColumnName(it) }

                    val nameIdx = result.getColumnIndex(KEY_NAME)
                    val valueIdx = result.getColumnIndex(KEY_VALUE)
                    if (nameIdx < 0 || valueIdx < 0) return@hookAfter

                    val names = origProj.toList()
                    val rows = ArrayList<MutableList<Any?>>()

                    var filteredEntryCount = 0
                    result.use {
                        while (it.moveToNext()) {
                            val name = it.getString(nameIdx) ?: continue
                            val (replaced, spoofed) = resolveSetting(caller, database, name)
                            val outValue = if (replaced) {
                                logD(TAG) { "@spoofSettings SK_QUERY $name in $database replaced for $caller" }
                                filteredEntryCount++
                                spoofed
                            } else {
                                it.getString(valueIdx)
                            }

                            if (replaced && outValue == null) continue

                            rows.add(names.map { key ->
                                when (key) {
                                    KEY_NAME -> name
                                    KEY_VALUE -> outValue
                                    else -> resolveColumnValue(result, key)
                                }
                            }.toMutableList())
                        }
                    }

                    if (filteredEntryCount > 0) {
                        logD(TAG) { "@spoofSettings QUERY-a $filteredEntryCount entries in $database replaced for $caller" }
                        service.increaseSettingsFilterCount(caller, filteredEntryCount)
                    }

                    hookData.result = buildCursor(names, rows)
                },
            )

            hookBeforeNAfter(
                CONTENT_PROVIDER_TRANSPORT_CLASS,
                "call",
                hookBefore = hookBefore@{ _, frame, hookData ->
                    val args = frame.dumpArgs()
                    val callingApps = getCallingPackages(args)
                    val caller = callingApps.firstOrNull {
                        service.isAnySettingsReplacementsEnabled(it)
                    } ?: return@hookBefore hookData.doSkipAfter()

                    val methodIdx = args.indexOfFirst {
                        it is String && it.startsWithMultiple("GET_", "LIST_")
                    }
                    if (methodIdx < 1) return@hookBefore hookData.doSkipAfter()

                    val authority = args[methodIdx - 1]
                    if (authority != AUTHORITY_NAME) return@hookBefore hookData.doSkipAfter()

                    val method = args[methodIdx] as? String ?: return@hookBefore hookData.doSkipAfter()

                    val database = method.substring(method.indexOf('_') + 1)
                    if (database !in validDBs) return@hookBefore hookData.doSkipAfter()

                    val name = args[methodIdx + 1] as? String

                    hookData.sharedData[SHARED_DATA_DATABASE] = database
                    hookData.sharedData[SHARED_DATA_CALLER] = caller
                    hookData.sharedData[SHARED_DATA_METHOD] = method
                    hookData.sharedData[KEY_NAME] = name

                    if (!method.startsWith("GET_")) return@hookBefore
                    if (name == null) return@hookBefore hookData.doSkipAfter()

                    val overriddenDatabase = getOverriddenDatabaseName(database, name)
                    if (overriddenDatabase != database) {
                        logD(TAG) { "@spoofSettings CALL-b redirect $database/$name -> $overriddenDatabase" }
                        frame.setArgument(methodIdx, "GET_$overriddenDatabase")
                        hookData.sharedData[SHARED_DATA_DATABASE] = overriddenDatabase
                    }
                },
                hookAfter = hookAfter@{ _, _, hookData ->
                    val caller = hookData.sharedData[SHARED_DATA_CALLER] as String
                    val method = hookData.sharedData[SHARED_DATA_METHOD] as String
                    val database = hookData.sharedData[SHARED_DATA_DATABASE] as String
                    val name = hookData.sharedData[KEY_NAME] as? String

                    logD(TAG) { "@spoofSettings CALL received caller: $caller, method: $method, name: $name" }

                    when (method) {
                        "GET_global", "GET_secure", "GET_system" -> {
                            val replacement = service.getSpoofedSetting(caller, name, database)
                            val returnVal = hookData.result as? Bundle
                            val realValue = returnVal?.getString(Settings.NameValueTable.VALUE)
                            if (replacement != null && realValue != null) {
                                logD(TAG) { "@spoofSettings CALL $name in $database replaced for $caller" }
                                (Bundle(returnVal)).apply {
                                    putString(Settings.NameValueTable.VALUE, replacement.value)
                                    hookData.result = this
                                }

                                service.increaseSettingsFilterCount(caller)
                            }
                        }
                        "LIST_global", "LIST_secure", "LIST_system" -> {
                            val returnVal = hookData.result as? Bundle ?: return@hookAfter
                            val lines = returnVal.getStringArrayList("result_settings_list") ?: return@hookAfter

                            val out = ArrayList<String>(lines.size)
                            var filteredEntryCount = 0
                            for (line in lines) {
                                val sep = line.indexOf('=')
                                if (sep <= 0) {
                                    out.add(line)
                                    continue
                                }

                                val key = line.substring(0, sep)
                                val dbName = getOverriddenDatabaseName(database, key)

                                val repl = service.getSpoofedSetting(caller, key, dbName)
                                if (repl == null) {
                                    out.add(line)
                                } else {
                                    filteredEntryCount++
                                    if (repl.value != null) out.add("$key=${repl.value}")
                                }
                            }

                            if (filteredEntryCount > 0) {
                                service.increaseSettingsFilterCount(caller, filteredEntryCount)
                                returnVal.putStringArrayList("result_settings_list", out)
                                hookData.result = returnVal
                            }
                        }
                    }
                }
            )
        }
    }

    private fun buildCursor(names: List<String>, rows: List<List<Any?>>) =
        MatrixCursor(names.toTypedArray(), rows.size).apply {
            rows.forEach { addRow(it) }
        }

    private fun resolveSetting(caller: String, database: String, name: String): Pair<Boolean, String?> {
        val dbName = getOverriddenDatabaseName(database, name)
        val repl = service.getSpoofedSetting(caller, name, dbName)
        return (repl != null) to repl?.value
    }

    @SuppressLint("Range")
    private fun resolveColumnValue(cursor: Cursor, col: String): Any? {
        val idx = cursor.getColumnIndex(col)
        if (idx < 0 || cursor.isNull(idx)) return null

        return when (cursor.getType(idx)) {
            Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(idx)
            Cursor.FIELD_TYPE_STRING  -> cursor.getString(idx)
            Cursor.FIELD_TYPE_FLOAT   -> cursor.getDouble(idx)
            Cursor.FIELD_TYPE_BLOB    -> cursor.getBlob(idx)
            else -> null
        }
    }

    private fun getCallingPackages(args: Array<Any?>): Array<String> {
        val callingUid = Binder.getCallingUid()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val attrSource = args.firstOrNullWithType<AttributionSource>()
            if (attrSource?.uid == callingUid && attrSource.packageName != null) {
                return arrayOf(attrSource.packageName!!)
            }
        }

        return ServiceUtils.getPackagesForUidLocal(pms, callingUid)
    }
}
