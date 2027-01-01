package com.nlhaiuy.nlive.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException

/** 界面上的更新状态。 */
class UpdateState(private val context: Context, private val watching: () -> Boolean) {
    var release by mutableStateOf<Release?>(null)
        private set
    var status by mutableStateOf("")
        private set
    var busy by mutableStateOf(false)
        private set

    /** 自动检查失败的原因，只在设置页显示，不打扰观看。 */
    var failure by mutableStateOf("")
        private set

    private var checking = false
    private var checkedAt: Long? = null

    /** 启动和回到前台时调用。已授权且没在观看时直接安装，避免打断直播。 */
    suspend fun checkOnLaunch() {
        val last = checkedAt
        if (checking || busy || (last != null && SystemClock.elapsedRealtime() - last < INTERVAL)) return
        checking = true
        try {
            release = Updater.check(context)
            checkedAt = SystemClock.elapsedRealtime() // 失败时不记录，下次回到前台再查
            failure = ""
            if (release != null && !watching() && Updater.awaitRunning() && Updater.authorized() && !watching()) {
                update(manual = false)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failure = "上次自动检查失败：${e.message}"
        } finally {
            checking = false
        }
    }

    /** 设置页手动检查，结果和错误都显示出来。 */
    suspend fun checkNow() {
        if (busy) return
        busy = true
        status = "正在检查…"
        try {
            release = Updater.check(context)
            failure = ""
            status = release?.let { "发现新版本 v${it.code}" } ?: "已是最新版本"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            status = "检查失败：${e.message}"
        } finally {
            busy = false
        }
    }

    suspend fun update(manual: Boolean = true) {
        val target = release ?: return
        if (busy) return
        busy = true
        try {
            if (manual && !Updater.authorize()) {
                // 没有 Shizuku 时用浏览器下载，手动安装
                status = "Shizuku 未运行或未授权，改用浏览器下载"
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target.url)))
                return
            }
            status = "正在下载新版本…"
            val apk = Updater.download(context, target) { percent ->
                if (percent >= 0) status = "正在下载新版本… $percent%"
            }
            if (!manual && watching()) {
                status = ""
                return
            }
            status = "正在安装…"
            val error = Updater.install(context, apk)
            status = if (error.isEmpty()) "" else "安装失败：$error"
        } catch (e: TimeoutCancellationException) {
            status = "连接 Shizuku 超时"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            status = "更新失败：${e.message}"
        } finally {
            busy = false
        }
    }

    private companion object {
        const val INTERVAL = 10 * 60 * 1000L
    }
}
