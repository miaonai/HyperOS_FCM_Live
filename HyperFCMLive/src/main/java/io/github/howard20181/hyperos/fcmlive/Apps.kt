package io.github.howard20181.hyperos.fcmlive

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.*
import androidx.core.content.edit
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.*
import java.text.Collator
import java.util.Locale

internal data class AppItem(
    val id: String, val label: String, val fcm: Boolean, val installed: Long, val updated: Long,
)

internal enum class Sort(val label: Int) {
    Name(R.string.by_name), Package(R.string.by_package),
    Installed(R.string.by_install), Updated(R.string.by_update),
}

internal data class Appearance(
    val mode: Int = 0,
    val predictive: Boolean = true,
    val autoUpdate: Boolean = false,
    val floatingBar: Boolean = true,
    val packageName: Boolean = true,
    val reverse: Boolean = false,
    val sort: Sort = Sort.Name,
    val channel: UpdateChannel = UpdateChannel.Beta,
) {
    companion object {
        fun load(prefs: SharedPreferences) = with(prefs) {
            Appearance(
                getInt("theme", 0).coerceIn(0, 2),
                getBoolean("predictive", true),
                getBoolean("autoUpdate", false),
                getBoolean("floatingBar", true),
                getBoolean("packageName", true),
                getBoolean("reverse", false),
                Sort.entries.find { it.name == getString("sort", null) } ?: Sort.Name,
                UpdateChannel.entries.find { it.name == getString("channel", null) } ?: UpdateChannel.Beta,
            )
        }
    }

    fun save(prefs: SharedPreferences) {
        prefs.edit {
            putInt("theme", mode)
            putBoolean("predictive", predictive)
            putBoolean("autoUpdate", autoUpdate)
            putBoolean("floatingBar", floatingBar)
            putBoolean("packageName", packageName)
            putBoolean("reverse", reverse)
            putString("sort", sort.name)
            putString("channel", channel.name)
        }
    }
}

internal fun List<AppItem>.ordered(sort: Sort, reverse: Boolean, locale: Locale): List<AppItem> {
    val collator = Collator.getInstance(locale).apply { strength = Collator.SECONDARY }
    val order = when (sort) {
        Sort.Name -> Comparator<AppItem> { a, b -> collator.compare(a.label, b.label) }
        Sort.Package -> compareBy { it.id }
        Sort.Installed -> compareByDescending { it.installed }
        Sort.Updated -> compareByDescending { it.updated }
    }.thenBy { it.id }
    return sortedWith(if (reverse) order.reversed() else order)
}

internal fun List<AppItem>.visible(query: String, policy: Policy): List<AppItem> {
    val term = query.trim()
    val (allowed, others) = filter {
        it.fcm && (term.isEmpty() || it.label.contains(term, ignoreCase = true) ||
            it.id.contains(term, ignoreCase = true))
    }.partition(policy::enabled)
    return allowed + others
}

internal class AppCatalog(private val context: Context, private val scope: CoroutineScope) {
    var apps by mutableStateOf<List<AppItem>?>(null)
        private set
    var failed by mutableStateOf(false)
        private set
    private var scan: Job? = null
    private var locale: Locale? = null
    private val icons = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private val decoding = Dispatchers.IO.limitedParallelism(3)

    fun reload(force: Boolean = false) {
        val current = Locale.getDefault()
        if (!force && current == locale && (apps != null || scan?.isActive == true)) return
        locale = current
        scan?.cancel()
        failed = false
        scan = scope.launch {
            try {
                apps = withContext(Dispatchers.IO) {
                    val pm = context.packageManager
                    val detector = FcmDetector(pm)
                    pm.getInstalledPackages(FcmDetector.PACKAGE_FLAGS).mapNotNull { pkg ->
                        ensureActive()
                        val ai = pkg.applicationInfo ?: return@mapNotNull null
                        if (pkg.packageName == context.packageName) return@mapNotNull null
                        val label = runCatching { ai.loadLabel(pm).toString() }.getOrDefault(pkg.packageName)
                        AppItem(pkg.packageName, label, detector.containsFcm(pkg), pkg.firstInstallTime, pkg.lastUpdateTime)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            }
        }
    }

    suspend fun icon(app: AppItem, px: Int): Bitmap? {
        val key = "${app.id}:${app.updated}:$px"
        icons.get(key)?.let { return it }
        return withContext(decoding) {
            runCatching { context.packageManager.getApplicationIcon(app.id).toBitmap(px, px) }
                .getOrNull()?.also { icons.put(key, it) }
        }
    }
}

internal fun marketName() = property("ro.product.marketname") ?: Build.MODEL

internal fun hyperOsVersion() = property("ro.mi.os.version.incremental")
    ?: Build.VERSION.INCREMENTAL.takeIf { it.startsWith("OS") }

private fun property(key: String): String? {
    // A vendor build property is not guaranteed on AOSP or all HyperOS variants.
    return runCatching {
        val process = ProcessBuilder("/system/bin/getprop", key).start()
        try {
            process.inputStream.bufferedReader().use { it.readLine()?.trim()?.takeUnless { it.isEmpty() || it.equals("unknown", true) } }
        } finally {
            process.destroy()
        }
    }.getOrNull()
}
