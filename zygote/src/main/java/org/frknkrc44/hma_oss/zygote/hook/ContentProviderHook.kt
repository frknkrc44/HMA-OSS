package org.frknkrc44.hma_oss.zygote.hook

import android.annotation.SuppressLint
import android.content.AttributionSource
import android.content.ContentResolver
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import icu.nullptr.hidemyapplist.common.Utils.startsWithMultiple
import org.frknkrc44.hma_oss.zygote.util.CollectionUtils.firstOrNullWithType
import org.frknkrc44.hma_oss.zygote.util.ContentProviderUtils.getOverriddenDatabaseName
import org.frknkrc44.hma_oss.zygote.util.ContextUtils.contentResolver
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.ServiceUtils
import org.frknkrc44.hma_oss.zygote.util.ServiceUtils.binderLocalScope
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.dumpArgs
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.CONTENT_PROVIDER_TRANSPORT_CLASS

class ContentProviderHook : IFrameworkHook {
    override val TAG = "ContentProviderHook"

    companion object {
        private val NV_PAIR = arrayOf("name", "value")
        private val ARG_SEL_REGEX = Regex("""(?i)(?<![\w.$])(\w+)\s*==?\s*\?""")
        private val LITERAL_SEL_REGEX = Regex(
        """(?i)(?<![\w.$])(\w+)\s*==?\s*(?:'((?:[^']|'')*)'|"((?:[^"]|"")*)")"""
        )
    }

    @Suppress("UNCHECKED_CAST")
    override fun load() {
        hooker.apply {
            // This code is so messy that I AM barely able to handle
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

                val singleName = if (segments.size >= 2) {
                    segments[1]
                } else {
                    val sel = projArgs?.getString(ContentResolver.QUERY_ARG_SQL_SELECTION)
                    val selArgs = projArgs?.getStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS)

                    if (sel == null) {
                        null
                    } else {
                        findNameMatchFromArgs(sel, selArgs ?: emptyArray())
                    }
                }

                logD(TAG) {
                    "@spoofSettings QUERY in ${callingApps.contentToString()}: $uri, ${projection?.contentToString()}, $projArgs"
                }

                val database = segments[0]

                logD(TAG) { "@spoofSettings QUERY received caller: $caller, database: $database" }

                val result = returnValue.result as? Cursor ?: return@hookAfter
                val hadRows = result.count > 0

                val columns = mutableMapOf<String, MutableList<Any?>>().apply {
                    for (i in 0 ..< result.columnCount) {
                        put(result.getColumnName(i), mutableListOf())
                    }
                }

                logD(TAG) { "@spoofSetting QUERY columns: ${columns.keys}" }

                val keyColumn = columns["name"]
                val valueColumn = columns["value"]

                if (singleName == null && keyColumn == null && valueColumn == null) {
                    logD(TAG) {
                        "@spoofSettings QUERY invalid query: $caller ($keyColumn, $valueColumn)"
                    }
                    return@hookAfter
                }

                val completeRows = if (singleName == null && (keyColumn == null || valueColumn == null)) {
                    callCrossCheck(uri, projArgs)
                } else null

                fun resolveKey(key: String): String? {
                    val index = columns.keys.indexOf(key)
                    if (index >= 0) return result.getString(index)

                    return when(key) {
                        "name" -> keyColumn?.get(result.position) as? String
                        "value" -> valueColumn?.get(result.position) as? String
                        else -> null
                    }
                }

                var filteredEntryCount = 0

                if (completeRows != null) {
                    for ((id, name, value) in completeRows) {
                        val dbName = getOverriddenDatabaseName(database, name)
                        val replacement = service.getSpoofedSetting(caller, name, dbName)

                        val outValue = if (replacement != null) {
                            logD(TAG) { "@spoofSettings SK_QUERY $name in $database replaced for $caller" }
                            filteredEntryCount++
                            replacement.value
                        } else {
                            value
                        }
                        if (outValue == null) continue

                        for (col in columns.keys) {
                            columns[col]!!.add(
                                when (col) {
                                    "name" -> name
                                    "value" -> outValue
                                    "_id" -> id
                                    else -> null
                                }
                            )
                        }
                    }

                    if (filteredEntryCount > 0) {
                        service.increaseSettingsFilterCount(caller, filteredEntryCount)
                    }

                    val size = columns.values.firstOrNull()?.size ?: 0
                    returnValue.result = MatrixCursor(columns.keys.toTypedArray(), size).apply {
                        for (i in 0 until size) {
                            val inner = mutableListOf<Any?>()
                            columns.values.forEach { inner.add(it[i]) }
                            addRow(inner)
                        }
                    }

                    return@hookAfter
                }

                while (result.moveToNext()) {
                    val name = singleName ?: resolveKey("name") ?: continue

                    val dbName = getOverriddenDatabaseName(database, name)
                    val replacement = service.getSpoofedSetting(caller, name, dbName)
                    val value = if (replacement != null) {
                        logD(TAG) { "@spoofSettings QUERY $name in $database replaced for $caller" }

                        filteredEntryCount++

                        replacement.value
                    } else {
                        resolveKey("value")
                    }

                    if (value == null) continue

                    keyColumn?.add(name)
                    valueColumn?.add(value)

                    if (columns.size > 2) {
                        for (otherCol in columns.keys.filter { it !in NV_PAIR }) {
                            val other = if (otherCol == "_id") {
                                result.getLong(columns.keys.indexOf(otherCol))
                            } else {
                                result.getString(columns.keys.indexOf(otherCol))
                            }

                            columns[otherCol]!!.add(other)
                        }
                    }
                }

                if (filteredEntryCount < 1) {
                    if (!hadRows && singleName != null) {
                        val dbName = getOverriddenDatabaseName(database, singleName)
                        val replacement = service.getSpoofedSetting(caller, singleName, dbName)
                        if (replacement?.value != null) {
                            keyColumn?.add(replacement.name)
                            valueColumn?.add(replacement.value)

                            if (columns.size > 2) {
                                for (otherCol in columns.keys.filter { it !in NV_PAIR }) {
                                    if (otherCol == "_id") {
                                        columns[otherCol]!!.add("1")
                                    } else {
                                        columns[otherCol]!!.add(null)
                                    }
                                }
                            }

                            result.close()
                            service.increaseSettingsFilterCount(caller)

                            returnValue.result = MatrixCursor(columns.keys.toTypedArray(), columns.size).apply {
                                val size = columns.values.firstOrNull()?.size ?: 0
                                for (i in 0 ..< size) {
                                    val inner = mutableListOf<Any?>()
                                    columns.values.forEach { inner.add(it[i]) }
                                    addRow(inner)
                                }
                            }
                        }

                        return@hookAfter
                    }

                    result.moveToFirst()
                    return@hookAfter
                }

                result.close()
                service.increaseSettingsFilterCount(caller, filteredEntryCount)

                returnValue.result = MatrixCursor(columns.keys.toTypedArray(), columns.size).apply {
                    val size = columns.values.firstOrNull()?.size ?: 0
                    for (i in 0 ..< size) {
                        val innerList = mutableListOf<Any?>()
                        columns.values.forEach { colVal ->
                            innerList.add(colVal[i])
                        }

                        addRow(innerList)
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

                val methodIdx = args.indexOfFirst {
                    it is String && it.startsWithMultiple("GET_", "LIST_")
                }
                if (methodIdx < 1) return@hookAfter
                val method = args[methodIdx] as String

                val authority = args[methodIdx - 1]
                if (authority != "settings") return@hookAfter

                val name = args[methodIdx + 1] as? String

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
                    "LIST_global", "LIST_secure", "LIST_system" -> {
                        val returnVal = returnValue.result as? Bundle ?: return@hookAfter
                        val lines = returnVal.getStringArrayList("result_settings_list") ?: return@hookAfter

                        val out = ArrayList<String>(lines.size)
                        val database = method.substring(method.indexOf('_') + 1)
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
                            returnValue.result = returnVal
                        }
                    }
                }
            }
        }
    }

    @SuppressLint("Range")
    private fun callCrossCheck(uri: Uri, queryArgs: Bundle?) = binderLocalScope {
        val query = contentResolver.query(
            uri,
            arrayOf("_id", "name", "value"),
            queryArgs,
            null
        ) ?: return@binderLocalScope emptyList()

        query.use {
            val idIdx = query.getColumnIndex("_id")
            val nameIdx = query.getColumnIndex("name")
            val valIdx = query.getColumnIndex("value")

            fun getStrIfNonNull(idx: Int) =
                if (idx >= 0 && !query.isNull(idx)) query.getString(idx) else null

            mutableListOf<Triple<Long, String, String>>().apply {
                while (query.moveToNext()) {
                    val name = getStrIfNonNull(nameIdx) ?: continue
                    val value = getStrIfNonNull(valIdx) ?: continue
                    val id = if (idIdx >= 0) query.getLong(idIdx) else 0L

                    add(Triple(id, name, value))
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

    // SQLite killed my mind after that line
    private fun findNameMatchFromArgs(selection: String, args: Array<String>): String? {
        val selectionMod = fixSelectionQuery(selection)
        val matches = ARG_SEL_REGEX.findAll(selectionMod).toList()
        if (matches.isNotEmpty()) {
            val out = LinkedHashMap<String, String>()
            for (m in matches) {
                val col = m.groupValues[1].lowercase()
                val idx = selectionMod.substring(0, m.range.first + m.value.indexOf('?')).count { it == '?' }
                if (idx in args.indices) out[col] = args[idx]
            }
            out["name"]?.let { return it }
        }

        var name: String? = null
        for (m in LITERAL_SEL_REGEX.findAll(selection)) {
            if (!m.groupValues[1].equals("name", ignoreCase = true)) continue
            val single = m.groups[2]
            name = single?.value?.replace("''", "'")
                ?: m.groups[3]?.value?.replace("\"\"", "\"")
        }

        return name
    }

    private fun fixSelectionQuery(selection: String): String {
        val builder = StringBuilder()
        var inQuote = false
        var i = 0
        var quote = '\u0000'

        while (i < selection.length) {
            val chara = selection[i]
            if (inQuote) {
                if (chara == quote) {
                    if (i + 1 < selection.length && selection[i + 1] == quote) {
                        builder.append("  ")
                        i += 2
                    } else {
                        inQuote = false
                        builder.append(' ')
                        i++
                    }
                } else {
                    builder.append(' ')
                    i++
                }
            } else {
                when (chara) {
                    '\'', '"' -> {
                        inQuote = true
                        quote = chara
                        builder.append(' ')
                    }
                    else -> builder.append(chara)
                }

                i++
            }
        }

        return builder.toString()
    }
}
