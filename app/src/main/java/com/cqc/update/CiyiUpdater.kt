package com.cqc.update

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.pm.PackageInfoCompat
import com.cqc.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

internal data class UpdateVersion(val parts: List<Int>, val stage: Int, val sequence: Int) : Comparable<UpdateVersion> {
    override fun compareTo(other: UpdateVersion): Int {
        for (i in parts.indices) {
            val difference = parts[i].compareTo(other.parts[i])
            if (difference != 0) return difference
        }
        val maturity = stage.compareTo(other.stage)
        return if (maturity == 0) sequence.compareTo(other.sequence) else maturity
    }

    companion object {
        private val pattern = Regex("""v?(\d+)\.(\d+)(?:\.(\d+))?(?:-(preview|beta|rc)\.(\d+))?""")

        fun parse(value: String): UpdateVersion? {
            val match = pattern.matchEntire(value) ?: return null
            val (major, minor, patch, stage, preview) = match.destructured
            val parts = listOf(major, minor, patch.ifEmpty { "0" }).map { it.toIntOrNull() ?: return null }
            val sequence = if (preview.isEmpty()) 0 else preview.toIntOrNull() ?: return null
            val maturity = when (stage) {
                "preview" -> 0
                "beta" -> 1
                "rc" -> 2
                else -> 3
            }
            return UpdateVersion(parts, maturity, sequence)
        }
    }
}

internal data class CiyiRelease(val tag: String, val url: String, val sha256: String, val size: Long)
internal data class DownloadedUpdate(val file: File, val versionCode: Long)

internal class CiyiUpdater(private val context: Context) {
    @Suppress("DEPRECATION")
    private val current: PackageInfo get() = context.packageManager.getPackageInfo(context.packageName, signingFlag)
    val versionName: String get() = current.versionName.orEmpty()
    private val signingFlag get() = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
        else PackageManager.GET_SIGNATURES

    suspend fun check(): CiyiRelease? = withContext(Dispatchers.IO) {
        val feed = "https://api.github.com/repos/cqc0101/Ciyi/releases?per_page=25"
        val response = connect(feed, setOf("api.github.com"))
        val bytes = try {
            response.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    coroutineContext.ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    check(output.size() + count <= 1024 * 1024) { "更新列表过大。" }
                    output.write(buffer, 0, count)
                }
                output.toString("UTF-8")
            }
        } finally {
            response.disconnect()
        }
        selectRelease(bytes, versionName)
    }

    suspend fun download(release: CiyiRelease, progress: (Float) -> Unit): DownloadedUpdate = withContext(Dispatchers.IO) {
        val file = File.createTempFile("ciyi-update-", ".apk", context.cacheDir)
        try {
            val connection = connect(release.url, ASSET_HOSTS)
            val digest = MessageDigest.getInstance("SHA-256")
            var received = 0L
            try {
                connection.inputStream.use { input ->
                    file.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var reported = -1
                        while (true) {
                            coroutineContext.ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            received += count
                            check(received <= release.size) { "下载文件大小与发布信息不符。" }
                            output.write(buffer, 0, count)
                            digest.update(buffer, 0, count)
                            val percent = (100 * received / release.size).toInt()
                            if (percent != reported) {
                                reported = percent
                                withContext(Dispatchers.Main) { progress(percent / 100f) }
                            }
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
            check(received == release.size && digest.digest().hex() == release.sha256) { "APK 校验失败。" }
            val code = validateApk(file)
            DownloadedUpdate(file, code)
        } catch (failure: Throwable) {
            file.delete()
            throw failure
        }
    }

    fun canInstall(): Boolean = Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    fun installerPermission(): Intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        Uri.parse("package:" + context.packageName))

    suspend fun install(update: DownloadedUpdate) = withContext(Dispatchers.IO) {
        val version = validateApk(update.file)
        check(version == update.versionCode && canInstall()) { "请允许词弈安装应用后重试。" }
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(update.file.length())
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val sessionId = installer.createSession(params)
        val prefs = context.getSharedPreferences(UPDATE_PREFS, Context.MODE_PRIVATE)
        try {
            installer.openSession(sessionId).use { session ->
                session.openWrite("base.apk", 0, update.file.length()).use { output ->
                    update.file.inputStream().use { input -> input.copyTo(output) }
                    session.fsync(output)
                }
                coroutineContext.ensureActive()
                check(prefs.edit().putLong(REOPEN_VERSION, version).commit()) { "无法保存更新状态。" }
                val callback = Intent(context, CiyiUpdateReceiver::class.java).setAction(INSTALL_RESULT)
                val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                val pending = PendingIntent.getBroadcast(context, sessionId, callback, mutable or PendingIntent.FLAG_UPDATE_CURRENT)
                session.commit(pending.intentSender)
            }
            update.file.delete()
        } catch (failure: Throwable) {
            runCatching { installer.abandonSession(sessionId) }
            prefs.edit().remove(REOPEN_VERSION).apply()
            throw failure
        }
    }

    @Suppress("DEPRECATION")
    private fun validateApk(file: File): Long {
        val installed = current
        val candidate = context.packageManager.getPackageArchiveInfo(file.absolutePath, signingFlag)
            ?: error("此文件不是有效的 APK。")
        val code = PackageInfoCompat.getLongVersionCode(candidate)
        check(candidate.packageName == context.packageName) { "APK 的应用包名不匹配。" }
        check(code > PackageInfoCompat.getLongVersionCode(installed)) { "APK 的版本号须高于当前安装版本。" }
        fun signatures(info: PackageInfo): Set<String> {
            val signatures = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
            return signatures.orEmpty().map { it.toByteArray().hex() }.toSet()
        }
        val expected = signatures(installed)
        check(expected.isNotEmpty() && expected == signatures(candidate)) { "APK 的签名与当前安装版本不同。" }
        return code
    }

    private fun connect(address: String, hosts: Set<String>): HttpURLConnection {
        var next = URL(address)
        repeat(6) {
            check(next.protocol == "https" && next.host in hosts && next.userInfo == null && next.port in setOf(-1, 443)) {
                "更新服务地址无效。"
            }
            val connection = next.openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 12_000
            connection.readTimeout = 18_000
            connection.setRequestProperty("User-Agent", "Ciyi-Android")
            if (next.host == "api.github.com") connection.setRequestProperty("Accept", "application/vnd.github+json")
            val status = try { connection.responseCode } catch (e: Exception) {
                connection.disconnect()
                throw e
            }
            if (status == 200) return connection
            val location = connection.getHeaderField("Location")
            connection.disconnect()
            if (status in setOf(301, 302, 303, 307, 308) && location != null) next = URL(next, location)
            else error("更新服务暂不可用（HTTP " + status + "）。")
        }
        error("更新服务跳转次数过多。")
    }

    companion object {
        private val ASSET_HOSTS = setOf("github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com")
        private val assetPath = Regex("""https://github\.com/cqc0101/Ciyi/releases/download/[A-Za-z0-9._-]+/[A-Za-z0-9._-]+\.apk""")
        private val checksum = Regex("sha256:[0-9a-f]{64}")

        fun selectRelease(response: String, installedVersion: String): CiyiRelease? {
            val current = UpdateVersion.parse(installedVersion) ?: error("无法识别当前应用版本。")
            val releases = JSONArray(response)
            var bestVersion = current
            var best: CiyiRelease? = null
            for (i in 0 until releases.length()) {
                val item = releases.getJSONObject(i)
                if (item.optBoolean("draft")) continue
                val tag = item.optString("tag_name")
                val version = UpdateVersion.parse(tag) ?: continue
                if (version <= bestVersion) continue
                val assets = item.optJSONArray("assets") ?: continue
                for (index in 0 until assets.length()) {
                    val asset = assets.getJSONObject(index)
                    val url = asset.optString("browser_download_url")
                    val hash = asset.optString("digest")
                    val length = asset.optLong("size")
                    if (asset.optString("state") == "uploaded" && assetPath.matches(url) &&
                        url.contains("/download/" + tag + "/") && checksum.matches(hash) && length in 1..150_000_000L) {
                        bestVersion = version
                        best = CiyiRelease(tag, url, hash.removePrefix("sha256:"), length)
                        break
                    }
                }
            }
            return best
        }
    }
}

private fun ByteArray.hex() = joinToString("") { "%02x".format(it.toInt() and 255) }
internal const val UPDATE_PREFS = "ciyi_update"
internal const val REOPEN_VERSION = "reopen_version"
private const val INSTALL_RESULT = "com.gamecollection.UPDATE_INSTALL_RESULT"

class CiyiUpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = context.getSharedPreferences(UPDATE_PREFS, Context.MODE_PRIVATE)
        when (intent.action) {
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                val expected = prefs.getLong(REOPEN_VERSION, 0)
                if (expected == 0L) return
                @Suppress("DEPRECATION")
                val actual = PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))
                if (actual < expected) return
                prefs.edit().remove(REOPEN_VERSION).apply()
                val open = Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                runCatching { context.startActivity(open) }
                notify(context, open, "更新已安装", "点按打开新版词弈。")
            }
            INSTALL_RESULT -> when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                PackageInstaller.STATUS_SUCCESS -> Unit
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    @Suppress("DEPRECATION")
                    val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirm) }
                    notify(context, confirm, "安装需要确认", "点按继续安装词弈更新。")
                }
                else -> {
                    prefs.edit().remove(REOPEN_VERSION).apply()
                    Toast.makeText(context, "更新未安装，可在设置中重新下载。", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun notify(context: Context, destination: Intent, title: String, body: String) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel("ciyi_updates", "词弈更新", NotificationManager.IMPORTANCE_DEFAULT))
            Notification.Builder(context, "ciyi_updates")
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }
        val action = PendingIntent.getActivity(context, title.hashCode(), destination,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        runCatching {
            manager.notify(42, builder.setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(title).setContentText(body).setContentIntent(action).setAutoCancel(true).build())
        }
    }
}

