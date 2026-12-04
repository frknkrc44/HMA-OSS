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

    private companion object {
        const val SYNTHETIC_SETTING_ID_BASE = 2_000_000L
        val ARG_SEL_REGEX = Regex("""(?i)(?<![\w.$])(\w+)\s*==?\s*\?""")
        val LITERAL_SEL_REGEX = Regex(
        """(?i)(?<![\w.$])(\w+)\s*==?\s*(?:'((?:[^']|'')*)'|"((?:[^"]|"")*)")"""
        )

        // keys used between hook stages
        const val AUTHORITY_NAME = "settings"
        const val KEY_ID = "_id"
        const val KEY_NAME = "name"
        const val KEY_VALUE = "value"

        const val SHARED_DATA_CALLER = "caller"
        const val SHARED_DATA_DATABASE = "database"
        const val SHARED_DATA_ORIG_PROJ = "origProj"
        const val SHARED_DATA_SINGLE_NAME = "singleName"
        const val SHARED_DATA_HAS_SELECTION = "hasSelection"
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

                    if (uri.authority != AUTHORITY_NAME) return@hookBefore

                    val segments = uri.pathSegments.ifEmpty { return@hookBefore }

                    val projection = args[uriIdx + 1] as? Array<String>
                    fun getNameFromArgs() = when (val arg = args[uriIdx + 2]) {
                        is Bundle -> arg.getString(ContentResolver.QUERY_ARG_SQL_SELECTION)?.let {
                            findNameMatchFromArgs(
                                it,
                                arg.getStringArray(
                                    ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS) ?: emptyArray()
                            )
                        }
                        is String -> findNameMatchFromArgs(
                            arg,
                            (args.getOrNull(uriIdx + 3) as? Array<String>) ?: emptyArray()
                        )
                        else -> null
                    }

                    val hasSelection = args[uriIdx + 2].let {
                        (
                                // bundle check (everything in one place)
                                it is Bundle && listOf(
                                    ContentResolver.QUERY_ARG_SQL_SELECTION,
                                    ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,
                                    ContentResolver.QUERY_ARG_LIMIT,
                                    ContentResolver.QUERY_ARG_OFFSET
                                ).any(it::containsKey)
                        ) || (
                                // string check for selection
                                !(it as? String).isNullOrEmpty()
                        )
                    }

                    val singleName = if (segments.size >= 2) {
                        segments[1]
                    } else {
                        getNameFromArgs()
                    }

                    val isNoKeysSpecified = projection.isNullOrEmpty()
                    val hasId = isNoKeysSpecified || KEY_ID in projection
                    val hasName = isNoKeysSpecified || KEY_NAME in projection
                    val hasValue = isNoKeysSpecified || KEY_VALUE in projection
                    if (!hasId && !hasName && !hasValue) {
                        logD(TAG) { "@spoofSettings QUERY-b invalid query: $caller" }

                        return@hookBefore
                    }

                    hookData.sharedData[SHARED_DATA_CALLER] = caller
                    hookData.sharedData[SHARED_DATA_DATABASE] = segments[0]
                    hookData.sharedData[SHARED_DATA_ORIG_PROJ] = if (isNoKeysSpecified) null else projection
                    hookData.sharedData[SHARED_DATA_SINGLE_NAME] = singleName
                    hookData.sharedData[SHARED_DATA_HAS_SELECTION] = hasSelection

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

                    val caller = hookData.sharedData[SHARED_DATA_CALLER] as? String ?: return@hookAfter
                    val database = hookData.sharedData[SHARED_DATA_DATABASE] as? String ?: return@hookAfter
                    val origProj = hookData.sharedData[SHARED_DATA_ORIG_PROJ] as? Array<String>
                        ?: Array(result.columnCount) { result.getColumnName(it) }
                    val singleName = hookData.sharedData[SHARED_DATA_SINGLE_NAME] as? String
                    val hasSelection = hookData.sharedData[SHARED_DATA_HAS_SELECTION] as? Boolean ?: false

                    val nameIdx = result.getColumnIndex(KEY_NAME)
                    val valueIdx = result.getColumnIndex(KEY_VALUE)
                    if (nameIdx < 0 || valueIdx < 0) return@hookAfter

                    val names = origProj.toList()
                    val rows = ArrayList<MutableList<Any?>>()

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

                    if (!hadRows && rows.isEmpty() && singleName != null) {
                        val (_, spoofed) = resolveSetting(caller, database, singleName)
                        if (spoofed != null) {
                            val id = if (KEY_ID in names) {
                                dataHolder.getOrPutSyntheticSettingId(caller, database, singleName) {
                                    SYNTHETIC_SETTING_ID_BASE + 1 +
                                            service.getSpoofedSettingNames(caller, database)
                                                .indexOf(singleName)
                                                .coerceAtLeast(0)
                                }
                            } else null

                            rows.add(names.map { key ->
                                when (key) {
                                    KEY_NAME -> singleName
                                    KEY_VALUE -> spoofed
                                    KEY_ID -> id
                                    else -> null
                                }
                            }.toMutableList())

                            filteredEntryCount++
                        }
                    }

                    val canAppend = names.any { it == KEY_ID || it == KEY_NAME || it == KEY_VALUE }
                    if (singleName == null && canAppend && !hasSelection) {
                        val idIndex = names.indexOf(KEY_ID)
                        val spoofedNames = service.getSpoofedSettingNames(caller, database)
                        val baseMax = if (idIndex >= 0)
                            rows.maxOfOrNull { (it[idIndex] as? Number)?.toLong() ?: 0L }
                                ?: SYNTHETIC_SETTING_ID_BASE
                        else 0L

                        for (name in spoofedNames) {
                            if (name in seenNames) continue
                            val value = service.getSpoofedSetting(caller, name, database)?.value ?: continue
                            val id = if (idIndex >= 0)
                                dataHolder.getOrPutSyntheticSettingId(caller, database, name) {
                                    baseMax + 1 + spoofedNames.indexOf(name)
                                }
                            else null
                            rows.add(names.map { key ->
                                when (key) {
                                    KEY_NAME -> name
                                    KEY_VALUE -> value
                                    KEY_ID -> id
                                    else -> null
                                }
                            }.toMutableList())

                            filteredEntryCount++
                        }
                    }

                    if (filteredEntryCount > 0) {
                        logD(TAG) { "@spoofSettings QUERY-a $filteredEntryCount entries in $database replaced for $caller" }
                        service.increaseSettingsFilterCount(caller, filteredEntryCount)
                    }

                    hookData.result = buildCursor(names, rows)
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
                if (authority != AUTHORITY_NAME) return@hookAfter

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
            out[KEY_NAME]?.let { return it }
        }

        var name: String? = null
        for (m in LITERAL_SEL_REGEX.findAll(selection)) {
            if (!m.groupValues[1].equals(KEY_NAME, ignoreCase = true)) continue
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
