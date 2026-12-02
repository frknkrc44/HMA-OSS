package org.frknkrc44.hma_oss.zygote.hook

import android.content.AttributionSource
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import org.frknkrc44.hma_oss.zygote.util.CollectionUtils.firstOrNullWithType
import org.frknkrc44.hma_oss.zygote.util.ContentProviderUtils.getOverriddenDatabaseName
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.ServiceUtils
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.dumpArgs
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.CONTENT_PROVIDER_TRANSPORT_CLASS

class ContentProviderHook : IFrameworkHook {
    override val TAG = "ContentProviderHook"

    companion object {
        private val NV_PAIR = arrayOf("name", "value")
    }

    @Suppress("UNCHECKED_CAST")
    override fun load() {
        hooker.apply {
            hookAfter(
                CONTENT_PROVIDER_TRANSPORT_CLASS,
                "query",
            ) { _, frame, returnValue ->
                val args = frame.dumpArgs()
                val callingApps = getCallingPackages(args)

                val caller = callingApps.firstOrNull { service.isAnySettingsReplacementsEnabled(it) }
                if (caller == null) return@hookAfter

                val uriIdx = args.indexOfFirst { it is Uri }
                if (uriIdx < 0) return@hookAfter
                val uri = args[uriIdx] as Uri

                if (uri.authority != "settings") return@hookAfter

                val segments = uri.pathSegments
                if (segments.isEmpty()) return@hookAfter

                val projection = args[uriIdx + 1] as? Array<String>
                val projArgs = args[uriIdx + 2] as? Bundle

                logD(TAG) {
                    "@spoofSettings QUERY in ${callingApps.contentToString()}: $uri, ${projection?.contentToString()}, $projArgs"
                }

                var database = segments[0]

                if (segments.size >= 2) {
                    val name = segments[1]

                    logD(TAG) { "@spoofSettings QUERY received caller: $caller, database: $database, name: $name, args: $projArgs" }

                    database = getOverriddenDatabaseName(database, name)

                    val replacement = service.getSpoofedSetting(caller, name, database)
                    if (replacement != null) {
                        val columnNames = projection ?: arrayOf("name", "value")
                        val nameInColumns = "name" in columnNames
                        val valueInColumns = "value" in columnNames

                        val returnedArray = when {
                            nameInColumns && valueInColumns -> arrayOf(replacement.name, replacement.value)
                            valueInColumns -> arrayOf(replacement.value)
                            nameInColumns -> arrayOf(replacement.name)
                            else -> return@hookAfter
                        }

                        logD(TAG) { "@spoofSettings QUERY $name in $database replaced for $caller" }
                        returnValue.result = MatrixCursor(columnNames, 1).apply {
                            addRow(returnedArray)
                        }

                        service.increaseSettingsFilterCount(caller)
                    }
                } else {
                    logD(TAG) { "@spoofSettings LIST_QUERY received caller: $caller, database: $database" }

                    val result = returnValue.result as? Cursor ?: return@hookAfter

                    val columns = mutableMapOf<String, MutableList<String?>>().apply {
                        for (i in 0 ..< result.columnCount) {
                            put(result.getColumnName(i), mutableListOf())
                        }
                    }

                    logD(TAG) { "@spoofSetting LIST_QUERY columns: ${columns.keys}" }

                    val keyColumn = columns["name"]
                    val valueColumn = columns["value"]

                    if (keyColumn == null || valueColumn == null) {
                        logD(TAG) { "@spoofSettings LIST_QUERY invalid query: $caller ($keyColumn, $valueColumn)" }
                        return@hookAfter
                    }

                    var filteredEntryCount = 0

                    while (result.moveToNext()) {
                        val name = result.getString(columns.keys.indexOf("name"))
                        keyColumn.add(name)

                        val dbName = getOverriddenDatabaseName(database, name)
                        val replacement = service.getSpoofedSetting(caller, name, dbName)
                        val value = if (replacement != null) {
                            logD(TAG) { "@spoofSettings QUERY $name in $database replaced for $caller" }

                            filteredEntryCount++

                            replacement.value
                        } else {
                            result.getString(columns.keys.indexOf("value"))
                        }

                        valueColumn.add(value)

                        if (columns.size > 2) {
                            for (otherCol in columns.keys.filter { it !in NV_PAIR }) {
                                val other = result.getString(columns.keys.indexOf(otherCol))

                                columns[otherCol]!!.add(other)
                            }
                        }
                    }

                    service.increaseSettingsFilterCount(caller, filteredEntryCount)

                    returnValue.result = MatrixCursor(columns.keys.toTypedArray(), columns.size).apply {
                        val size = columns.values.first().size
                        for (i in 0 ..< size) {
                            val innerList = mutableListOf<String?>()

                            columns.values.forEach { colVal ->
                                innerList.add(colVal[i])
                            }

                            addRow(innerList)
                        }
                    }
                }
            }

            hookAfter(
                CONTENT_PROVIDER_TRANSPORT_CLASS,
                "call",
            ) { _, frame, returnValue ->
                val args = frame.dumpArgs()
                val callingApps = getCallingPackages(args)
                val caller = callingApps.firstOrNull { service.isAnySettingsReplacementsEnabled(it) }
                if (caller == null) return@hookAfter

                val nameIdx = args.indexOfLast { it is String }
                if (nameIdx < 2) return@hookAfter

                val authority = args[nameIdx - 2]
                if (authority != "settings") return@hookAfter

                val name = args[nameIdx] as? String
                val method = args[nameIdx - 1] as? String

                logD(TAG) { "@spoofSettings CALL received caller: ${callingApps.contentToString()}, method: $method, name: $name" }

                when (method) {
                    "GET_global", "GET_secure", "GET_system" -> {
                        val database = method.substring(method.indexOf('_') + 1)
                        val overriddenDatabase = getOverriddenDatabaseName(database, name!!)
                        val replacement = service.getSpoofedSetting(caller, name, overriddenDatabase)
                        if (replacement != null) {
                            logD(TAG) { "@spoofSettings CALL $name in $database replaced for $caller" }

                            val returnVal = returnValue.result as? Bundle
                            (if (returnVal != null) Bundle(returnVal) else Bundle()).apply {
                                putString(Settings.NameValueTable.VALUE, replacement.value)
                                returnValue.result = this
                            }

                            service.increaseSettingsFilterCount(caller)
                        }
                    }
                }
            }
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
