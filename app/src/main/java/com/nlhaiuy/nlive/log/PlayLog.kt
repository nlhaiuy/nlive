package com.nlhaiuy.nlive.log

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/** 记在本机的播放日志，用来查卡顿和报错。不记完整地址和账号信息。 */
object PlayLog {
    private const val LIMIT = 300_000L // 超过后只留后一半

    private var file: File? = null
    private var prefs: SharedPreferences? = null

    /** 日志总开关，关掉后什么都不记。 */
    @Volatile
    var enabled = true
        private set

    fun switch(on: Boolean) {
        enabled = on
        prefs?.edit()?.putBoolean("log_on", on)?.apply()
    }
    private val writer = Executors.newSingleThreadExecutor()
    private val url = Regex("""\b(?:https?|wss?)://([^/\s?]+)\S*""")

    fun init(context: Context) {
        if (file != null) return
        val target = File(context.filesDir, "play.log")
        file = target
        prefs = context.getSharedPreferences("live", Context.MODE_PRIVATE)
        enabled = prefs?.getBoolean("log_on", true) ?: true
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        add("—— 启动 nlive $version，${Build.MANUFACTURER} ${Build.MODEL}，安卓 ${Build.VERSION.RELEASE} ——")
        // 闪退也记下来
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            if (enabled) runCatching { target.appendText(line("闪退：" + error.stackTraceToString().take(4000))) }
            previous?.uncaughtException(thread, error)
        }
    }

    /** 地址里常带登录和防盗链参数，只留域名。 */
    fun clean(text: String): String = url.replace(text) { it.groupValues[1] }

    private fun line(message: String) =
        SimpleDateFormat("MM-dd HH:mm:ss.SSS ", Locale.US).format(Date()) + clean(message) + "\n"

    fun add(message: String) {
        val target = file ?: return
        if (!enabled) return
        val text = line(message)
        writer.execute {
            runCatching {
                if (target.length() > LIMIT) {
                    val old = target.readText()
                    target.writeText(old.substring(old.indexOf('\n', old.length / 2) + 1))
                }
                target.appendText(text)
            }
        }
    }

    /** 按时间从早到晚。 */
    fun read(): List<String> = writer.submit<List<String>> {
        file?.takeIf { it.exists() }?.readLines().orEmpty()
    }.get()

    fun clear() {
        writer.submit { file?.delete() }.get()
    }
}
