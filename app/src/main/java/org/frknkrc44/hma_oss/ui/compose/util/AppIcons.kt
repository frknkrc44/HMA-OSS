package org.frknkrc44.hma_oss.ui.compose.util

import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.drawable.toBitmap
import icu.nullptr.hidemyapplist.util.PackageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens

/** Installed-app icons rendered at a fixed pixel size, shared by every redesigned screen. */
object AppIconCache {
    private val cache = LruCache<String, ImageBitmap>(400)

    private fun key(packageName: String, sizePx: Int) = "$packageName@$sizePx"

    fun get(packageName: String, sizePx: Int): ImageBitmap? = cache.get(key(packageName, sizePx))

    /** Blocking; call off the main thread. Null when the app has no loadable icon. */
    fun load(packageName: String, sizePx: Int): ImageBitmap? {
        get(packageName, sizePx)?.let { return it }
        return runCatching {
            PackageHelper.loadAppIcon(packageName).toBitmap(sizePx, sizePx).asImageBitmap()
        }.getOrNull()?.also { cache.put(key(packageName, sizePx), it) }
    }

    /** Drops every icon, e.g. after the app list was refreshed (icons may have changed). */
    fun clear() = cache.evictAll()
}

/**
 * Icon of [packageName] at [size], loaded off the main thread and cached in [AppIconCache].
 * A failed load is retried when [retryKey] changes (e.g. once the app's label resolves).
 */
@Composable
fun rememberAppIcon(packageName: String, size: Dp = HmaDimens.AppIconSize, retryKey: Any? = null): ImageBitmap? {
    if (LocalInspectionMode.current) return null
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    val icon by produceState(AppIconCache.get(packageName, sizePx), packageName, sizePx, retryKey) {
        // Also runs when the keys change, so a reused slot never keeps the previous app's icon
        value = AppIconCache.get(packageName, sizePx)
        if (value == null) value = withContext(Dispatchers.IO) { AppIconCache.load(packageName, sizePx) }
    }
    return icon
}
