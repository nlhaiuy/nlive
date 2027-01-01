package com.nlhaiuy.nlive.update

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.ParcelFileDescriptor
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONException
import org.json.JSONObject
import rikka.shizuku.Shizuku
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume

data class Release(val code: Long, val url: String)

object Updater {
    private const val REPO = "https://github.com/nlhaiuy/nlive"
    const val DOWNLOAD_PAGE = "$REPO/releases/latest"

    private const val API = "https://api.github.com/repos/nlhaiuy/nlive/releases/latest"

    /**
     * 有新版本时返回它，否则返回 null。
     * 先用网页跳转取版本号（不限次数），连不上时换接口再试，最后回到网页。
     */
    suspend fun check(context: Context): Release? = withContext(Dispatchers.IO) {
        val code = retrying(::latestFromPage, ::latestFromApi, ::latestFromPage)
        val installed = PackageInfoCompat.getLongVersionCode(
            context.packageManager.getPackageInfo(context.packageName, 0)
        )
        if (code > installed) Release(code, "$REPO/releases/download/v$code/nlive.apk") else null
    }

    internal fun latestFromPage(): Long {
        val conn = connect(DOWNLOAD_PAGE)
        try {
            conn.instanceFollowRedirects = false
            check(conn.responseCode in 300..399) { "请求失败 ${conn.responseCode}" }
            val location = conn.getHeaderField("Location").orEmpty()
            return location.substringAfterLast("/v").toLongOrNull() ?: error("没有读到版本号")
        } finally {
            conn.disconnect()
        }
    }

    internal fun latestFromApi(): Long {
        val conn = connect(API)
        try {
            check(conn.responseCode == 200) { "请求失败 ${conn.responseCode}" }
            val json = conn.inputStream.bufferedReader().use { it.readText() }
            return JSONObject(json).getString("tag_name").removePrefix("v").toLongOrNull()
                ?: error("没有读到版本号")
        } finally {
            conn.disconnect()
        }
    }

    /** 依次尝试，间隔 2 秒；全部失败时抛出最后一个错误。 */
    private suspend fun <T> retrying(vararg attempts: () -> T): T {
        var failure: IOException? = null
        var other: IllegalStateException? = null
        attempts.forEachIndexed { index, attempt ->
            if (index > 0) delay(2000)
            try {
                return attempt()
            } catch (e: IOException) {
                failure = e
                other = null
            } catch (e: IllegalStateException) {
                other = e
            } catch (e: JSONException) {
                other = IllegalStateException("返回内容无法解析", e)
            }
        }
        throw other ?: failure ?: IllegalStateException("检查失败")
    }

    suspend fun download(context: Context, release: Release, onProgress: (Int) -> Unit = {}): File =
        withContext(Dispatchers.IO) {
            val file = File(context.cacheDir, "update.apk")
            val fetch = {
                val conn = connect(release.url)
                try {
                    check(conn.responseCode == 200) { "请求失败 ${conn.responseCode}" }
                    val total = conn.contentLengthLong
                    conn.inputStream.use { input ->
                        file.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var done = 0L
                            var shown = -1
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                output.write(buffer, 0, count)
                                done += count
                                val percent = if (total > 0) (done * 100 / total).toInt() else -1
                                if (percent != shown) {
                                    shown = percent
                                    onProgress(percent)
                                }
                            }
                        }
                    }
                    val name = context.packageManager.getPackageArchiveInfo(file.path, 0)?.packageName
                    check(name == context.packageName) { "安装包不完整" }
                    file
                } finally {
                    conn.disconnect()
                }
            }
            retrying(fetch, fetch, fetch)
        }

    private fun connect(url: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 15000
        return conn
    }

    /** 应用刚启动时 Shizuku 的连接可能还没送到，稍等一会儿。 */
    suspend fun awaitRunning(): Boolean = withTimeoutOrNull(5000) {
        suspendCancellableCoroutine<Unit> { cont ->
            val listener = object : Shizuku.OnBinderReceivedListener {
                override fun onBinderReceived() {
                    Shizuku.removeBinderReceivedListener(this)
                    if (cont.isActive) cont.resume(Unit)
                }
            }
            cont.invokeOnCancellation { Shizuku.removeBinderReceivedListener(listener) }
            Shizuku.addBinderReceivedListenerSticky(listener)
        }
    } != null

    fun running(): Boolean = Shizuku.pingBinder() && !Shizuku.isPreV11()

    fun authorized(): Boolean =
        running() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED

    suspend fun authorize(): Boolean {
        if (!running()) return false
        if (authorized()) return true
        return suspendCancellableCoroutine { cont ->
            val listener = object : Shizuku.OnRequestPermissionResultListener {
                override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                    Shizuku.removeRequestPermissionResultListener(this)
                    cont.resume(grantResult == PackageManager.PERMISSION_GRANTED)
                }
            }
            Shizuku.addRequestPermissionResultListener(listener)
            cont.invokeOnCancellation { Shizuku.removeRequestPermissionResultListener(listener) }
            Shizuku.requestPermission(1)
        }
    }

    /** 成功时应用会被系统结束；返回值非空表示失败原因。 */
    suspend fun install(context: Context, apk: File): String {
        val args = Shizuku.UserServiceArgs(
            ComponentName(context.packageName, InstallerService::class.java.name)
        ).daemon(false).processNameSuffix("installer").version(1)
        var connection: ServiceConnection? = null
        try {
            val service = withTimeout(10_000) {
                suspendCancellableCoroutine<IInstaller> { cont ->
                    val conn = object : ServiceConnection {
                        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                            if (cont.isActive) cont.resume(IInstaller.Stub.asInterface(binder))
                        }

                        override fun onServiceDisconnected(name: ComponentName) {}
                    }
                    connection = conn
                    Shizuku.bindUserService(args, conn)
                }
            }
            return withContext(Dispatchers.IO) {
                ParcelFileDescriptor.open(apk, ParcelFileDescriptor.MODE_READ_ONLY).use {
                    service.install(it, apk.length())
                }
            }
        } finally {
            connection?.let { Shizuku.unbindUserService(args, it, true) }
        }
    }
}
