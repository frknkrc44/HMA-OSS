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
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.ServiceUtils
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.dumpArgs
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.setArgument
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.CONTENT_PROVIDER_TRANSPORT_CLASS

class ContentProviderHook : IFrameworkHook {
    override val TAG = "ContentProviderHook"

    companion object {
        private const val PLACEHOLDER_ID = 1L
        private val ARG_SEL_REGEX = Regex("""(?i)(?<![\w.$])(\w+)\s*==?\s*\?""")
        private val LITERAL_SEL_REGEX = Regex(
        """(?i)(?<![\w.$])(\w+)\s*==?\s*(?:'((?:[^']|'')*)'|"((?:[^"]|"")*)")"""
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
                    } ?: return@hookBefore

                    val uriIdx = args.indexOfFirst { it is Uri }
                    if (uriIdx < 0) return@hookBefore
                    val uri = args[uriIdx] as Uri

                    if (uri.authority != "settings") return@hookBefore

                    val segments = uri.pathSegments.ifEmpty { return@hookBefore }

                    val projection = args[uriIdx + 1] as? Array<String>
                    if (projection != null && projection.size != projection.toSet().size) {
                        logD(TAG) { "@spoofSettings QUERY-b duplicate projection: $caller, ${projection.contentToString()}" }
                        return@hookBefore
                    }
                    val projArgs = args[uriIdx + 2] as? Bundle

                    val singleName = if (segments.size >= 2) {
                        segments[1]
                    } else {
                        projArgs?.getString(ContentResolver.QUERY_ARG_SQL_SELECTION)?.let {
                            findNameMatchFromArgs(
                                it,
                                projArgs.getStringArray(
                                    ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS) ?: emptyArray()
                            )
                        }
                    }

                    val hasName = projection == null || "name" in projection
                    val hasValue = projection == null || "value" in projection
                    if (!hasName && !hasValue) {
                        logD(TAG) { "@spoofSettings QUERY-b invalid query: $caller" }

                        return@hookBefore
                    }

                    hookData.sharedData["caller"] = caller
                    hookData.sharedData["database"] = segments[0]
                    hookData.sharedData["origProj"] = projection
                    hookData.sharedData["singleName"] = singleName

                    logD(TAG) {
                        "@spoofSettings QUERY-b in $caller: $uri, ${projection.contentToString()}, $projArgs"
                    }

                    if (projection != null && (!hasName || !hasValue)) {
                        val cols = projection.toMutableSet()

                        if (!hasName) cols += "name"
                        if (!hasValue) cols += "value"

                        frame.setArgument(uriIdx + 1, cols.toTypedArray())
                    }
                },
                hookAfter = hookAfter@{ _, _, hookData ->
                    val result = hookData.result as? Cursor ?: return@hookAfter

                    val caller = hookData.sharedData["caller"] as? String ?: return@hookAfter
                    val database = hookData.sharedData["database"] as? String ?: return@hookAfter
                    val origProj = hookData.sharedData["origProj"] as? Array<String>
                        ?: Array(result.columnCount) { result.getColumnName(it) }
                    val singleName = hookData.sharedData["singleName"] as? String

                    val nameIdx = result.getColumnIndex("name")
                    val valueIdx = result.getColumnIndex("value")
                    if (nameIdx < 0 || valueIdx < 0) return@hookAfter

                    val columns = linkedMapOf<String, MutableList<Any?>>().apply {
                        origProj.forEach { put(it, mutableListOf()) }
                    }

                    var filteredEntryCount = 0
                    val seenNames = HashSet<String>()
                    val hadRows = result.count > 0
                    result.use {
                        while (it.moveToNext()) {
                            val name = it.getString(nameIdx) ?: continue
                            seenNames.add(name)
                            val (replaced, spoofed) = resolveSetting(caller, database, name)
                            val outValue = if (replaced) {
                                logD(TAG) { "@spoofSettings SK_QUERY $name in $database replaced for $caller" }
                                filteredEntryCount++
                                spoofed
                            } else {
                                it.getString(valueIdx)
                            }

                            if (outValue == null && (singleName != null || "_id" !in columns)) continue

                            columns.keys.forEach { key ->
                                val colVal = when (key) {
                                    "name" -> name
                                    "value" -> outValue
                                    else -> resolveColumnValue(result, key)
                                }

                                columns[key]?.add(colVal)
                            }
                        }
                    }

                    if (!hadRows && columns.values.firstOrNull()?.isEmpty() != false && singleName != null) {
                        val (_, spoofed) = resolveSetting(caller, database, singleName)
                        if (spoofed != null) {
                            columns.keys.forEach { key ->
                                val colVal = when (key) {
                                    "name" -> singleName
                                    "value" -> spoofed
                                    "_id" -> PLACEHOLDER_ID
                                    else -> null
                                }

                                columns[key]?.add(colVal)
                            }

                            filteredEntryCount++
                        }
                    }

                    val isSplit = columns.size == 1 || (columns.size == 2 && "name" in columns && "value" in columns)
                    if (singleName == null && isSplit) {
                        for (name in service.getSpoofedSettingNames(caller, database)) {
                            if (name in seenNames) continue
                            val value = service.getSpoofedSetting(caller, name, database)?.value ?: continue
                            columns["name"]?.add(name)
                            columns["value"]?.add(value)

                            filteredEntryCount++
                        }
                    }

                    if (filteredEntryCount > 0) {
                        logD(TAG) { "@spoofSettings QUERY-a $filteredEntryCount entries in $database replaced for $caller" }
                        service.increaseSettingsFilterCount(caller, filteredEntryCount)
                    }

                    hookData.result = buildCursor(columns)
                },
            )

            hookAfter(
                CONTENT_PROVIDER_TRANSPORT_CLASS,
                "call",
            ) { _, frame, hookData ->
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

                            val returnVal = hookData.result as? Bundle
                            (if (returnVal != null) Bundle(returnVal) else Bundle()).apply {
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

                        val present = out.mapNotNull { line ->
                            line.substringBefore('=').takeIf { '=' in line }
                        }.toHashSet()

                        for (name in service.getSpoofedSettingNames(caller, database)) {
                            if (name in present) continue
                            val repl = service.getSpoofedSetting(caller, name, database) ?: continue
                            if (repl.value != null) {
                                out.add("$name=${repl.value}")
                                filteredEntryCount++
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
        }
    }

    private fun buildCursor(columns: Map<String, MutableList<Any?>>): MatrixCursor {
        val size = columns.values.firstOrNull()?.size ?: 0
        return MatrixCursor(columns.keys.toTypedArray(), size).apply {
            for (i in 0 until size) {
                addRow(columns.values.map { it[i] })
            }
        }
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
