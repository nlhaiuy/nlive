package com.nlhaiuy.nlive.update

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.ParcelFileDescriptor
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import rikka.shizuku.Shizuku
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume

data class Release(val code: Long, val url: String)

object Updater {
    private const val REPO = "https://github.com/nlhaiuy/nlive"
    const val DOWNLOAD_PAGE = "$REPO/releases/latest"

    /** 有新版本时返回它，否则返回 null。用网页跳转取版本号，不受接口调用次数限制。 */
    suspend fun check(context: Context): Release? = withContext(Dispatchers.IO) {
        val conn = URL(DOWNLOAD_PAGE).openConnection() as HttpURLConnection
        val location = try {
            conn.connectTimeout = 8000
            conn.readTimeout = 15000
            conn.instanceFollowRedirects = false
            check(conn.responseCode in 300..399) { "请求失败 ${conn.responseCode}" }
            conn.getHeaderField("Location").orEmpty()
        } finally {
            conn.disconnect()
        }
        val code = location.substringAfterLast("/v").toLongOrNull() ?: error("没有读到版本号")
        val installed = PackageInfoCompat.getLongVersionCode(
            context.packageManager.getPackageInfo(context.packageName, 0)
        )
        if (code > installed) Release(code, "$REPO/releases/download/v$code/nlive.apk") else null
    }

    suspend fun download(context: Context, release: Release): File = withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, "update.apk")
        open(release.url).inputStream.use { input -> file.outputStream().use { input.copyTo(it) } }
        val name = context.packageManager.getPackageArchiveInfo(file.path, 0)?.packageName
        check(name == context.packageName) { "安装包不正确" }
        file
    }

    private fun open(url: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 15000
        check(conn.responseCode == 200) { "请求失败 ${conn.responseCode}" }
        return conn
    }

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
