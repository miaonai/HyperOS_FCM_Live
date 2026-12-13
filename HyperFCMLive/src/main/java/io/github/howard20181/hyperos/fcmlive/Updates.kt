package io.github.howard20181.hyperos.fcmlive

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.*
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

internal const val REPO = "miaonai/HyperOS_FCM_Live"
internal const val SOURCE = "https://github.com/$REPO"
private const val MAX_APK = 64L * 1024 * 1024
private val apkPattern = Regex("""HyperFCMLive-([0-9A-Za-z.-]+)\.([0-9]+)-release\.apk""")

internal data class Release(val code: Long, val version: String, val url: String, val size: Long, val hash: String)

internal enum class UpdateChannel(val label: Int, val endpoint: String) {
    Stable(R.string.stable, "latest"), Beta(R.string.beta, "tags/nightly"),
}

internal fun latest(json: String, channel: UpdateChannel): Release {
    val data = JSONObject(json)
    val tag = data.getString("tag_name")
    require(!data.getBoolean("draft"))
    if (channel == UpdateChannel.Beta) require(tag == "nightly")
    else require(!data.getBoolean("prerelease") && tag.matches(Regex("v?[0-9][0-9A-Za-z.-]*")))
    val assets = data.getJSONArray("assets")
    return (0 until assets.length()).mapNotNull { index ->
        val asset = assets.getJSONObject(index)
        val name = asset.optString("name")
        val match = apkPattern.matchEntire(name) ?: return@mapNotNull null
        if (asset.optString("state") != "uploaded") return@mapNotNull null
        val (version, code) = match.destructured
        val url = "$SOURCE/releases/download/$tag/$name"
        require(asset.getString("browser_download_url") == url)
        val digest = asset.getString("digest")
        require(digest.matches(Regex("sha256:[a-f0-9]{64}")))
        Release(code.toLong(), version, url, asset.getLong("size").also { require(it in 1..MAX_APK) },
            digest.substringAfter(':'))
    }.maxByOrNull { it.code } ?: error("Missing release APK")
}

private fun <T> request(url: String, read: (HttpsURLConnection) -> T): T {
    val connection = URL(url).openConnection() as HttpsURLConnection
    return try {
        connection.connectTimeout = 15000
        connection.readTimeout = 30000
        connection.useCaches = false
        connection.setRequestProperty("User-Agent", "HyperFCMLive/" + BuildConfig.VERSION_NAME)
        check(connection.responseCode == 200 && connection.url.protocol == "https")
        read(connection)
    } finally {
        connection.disconnect()
    }
}

@Suppress("DEPRECATION")
private fun PackageInfo.signers() = if (Build.VERSION.SDK_INT >= 28)
    signingInfo?.apkContentsSigners?.toSet() else signatures?.toSet()

@Suppress("DEPRECATION")
private fun Context.verify(file: File, release: Release) {
    check(file.length() == release.size)
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().buffered().use { input ->
        val bytes = ByteArray(32768)
        while (true) {
            val count = input.read(bytes)
            if (count < 0) break
            digest.update(bytes, 0, count)
        }
    }
    check(digest.digest().joinToString("") { "%02x".format(it) } == release.hash)
    val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
        else PackageManager.GET_SIGNATURES
    val installed = packageManager.getPackageInfo(packageName, flags)
    val apk = checkNotNull(packageManager.getPackageArchiveInfo(file.path, flags))
    check(apk.packageName == packageName && PackageInfoCompat.getLongVersionCode(apk) == release.code)
    check(release.code > PackageInfoCompat.getLongVersionCode(installed))
    val trusted = installed.signers()
    check(!trusted.isNullOrEmpty() && trusted == apk.signers())
}

class UpdateProvider : FileProvider()

private val Context.updateDir get() = File(cacheDir, "updates")

class UpdateCleanup : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.getAction() == Intent.ACTION_MY_PACKAGE_REPLACED) {
            context.updateDir.listFiles()?.forEach { it.delete() }
        }
    }
}

internal enum class Step { Check, Checking, Current, Download, Downloading, Install, Verifying, Failed }

internal class Updates(private val context: Context, private val scope: CoroutineScope) {
    var step by mutableStateOf(Step.Check)
        private set
    var release by mutableStateOf<Release?>(null)
        private set
    var percent by mutableIntStateOf(0)
        private set
    private val apk get() = File(context.updateDir, "update.apk")
    val busy get() = step == Step.Checking || step == Step.Downloading || step == Step.Verifying

    fun reset() {
        check(!busy)
        step = Step.Check
        release = null
        apk.delete()
    }

    fun check(channel: UpdateChannel, automatic: Boolean = false) {
        if (step !in listOf(Step.Check, Step.Current, Step.Failed)) return
        step = Step.Checking
        scope.launch {
            try {
                release = withContext(Dispatchers.IO) {
                    request("https://api.github.com/repos/$REPO/releases/${channel.endpoint}") {
                        it.inputStream.bufferedReader().use { reader -> latest(reader.readText(), channel) }
                    }
                }
                step = if (release!!.code > BuildConfig.VERSION_CODE) Step.Download else Step.Current
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                step = if (automatic) Step.Check else Step.Failed
            }
        }
    }

    fun download() {
        val target = release ?: return
        if (step != Step.Download) return
        percent = 0
        step = Step.Downloading
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    context.updateDir.mkdirs()
                    val part = File(context.updateDir, "partial.apk")
                    try {
                        request(target.url) { connection ->
                            connection.inputStream.use { input ->
                                part.outputStream().buffered().use { output ->
                                    val buffer = ByteArray(32768)
                                    var total = 0L
                                    while (true) {
                                        val n = input.read(buffer)
                                        if (n < 0) break
                                        total += n
                                        check(total <= target.size)
                                        output.write(buffer, 0, n)
                                        percent = (total * 100 / target.size).toInt()
                                    }
                                }
                            }
                        }
                        context.verify(part, target)
                        check(part.renameTo(apk))
                    } finally {
                        part.delete()
                    }
                }
                step = Step.Install
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                step = Step.Failed
            }
        }
    }

    suspend fun installer(): Intent? {
        val target = release ?: return null
        if (step != Step.Install) return null
        step = Step.Verifying
        try {
            return withContext(Dispatchers.IO) {
                context.verify(apk, target)
                val uri = FileProvider.getUriForFile(context, context.packageName + ".updates", apk)
                Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            step = Step.Failed
            return null
        } finally {
            if (step == Step.Verifying) step = Step.Install
        }
    }
}
