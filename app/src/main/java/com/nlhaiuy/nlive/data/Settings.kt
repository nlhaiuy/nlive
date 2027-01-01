package com.nlhaiuy.nlive.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** 应用设置。改动立即写入本机，界面随之刷新。 */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("live", Context.MODE_PRIVATE)

    private val reloads = mutableListOf<() -> Unit>()

    /** 从备份恢复后重新读一遍。 */
    fun reload() = reloads.forEach { it() }

    var videoFit by int("set_fit", 0) // 0 适应 1 拉伸 2 铺满
    var qualityWifi by int("set_quality_wifi", 0) // 0 记住上次 1 最高 2 中等 3 最低
    var qualityMobile by int("set_quality_mobile", 0)
    var autoFullscreen by boolean("set_auto_full", false)
    var doubleTapPause by boolean("set_double_pause", true)
    var chatSize by int("set_chat_size", 14)
    var theme by int("set_theme", 0) // 0 浅色 1 深色 2 跟随系统
    var dynamicColor by boolean("set_dynamic", true)
    var autoUpdate by boolean("set_auto_update", true)
    var followRefresh by int("set_follow_refresh", 0) // 分钟，0 为不自动刷新

    var startTab by int("set_start_tab", 0) // 0 关注 1 推荐
    var platformOrder by string("set_platform_order", "")
    var autoUpload by boolean("set_auto_upload", false)

    private fun string(key: String, default: String) =
        Stored({ prefs.getString(key, default).orEmpty() }) { putString(key, it) }

    private fun int(key: String, default: Int) =
        Stored({ prefs.getInt(key, default) }) { putInt(key, it) }

    private fun boolean(key: String, default: Boolean) =
        Stored({ prefs.getBoolean(key, default) }) { putBoolean(key, it) }

    private inner class Stored<T>(read: () -> T, private val write: SharedPreferences.Editor.(T) -> Unit) :
        ReadWriteProperty<Any?, T> {
        private var state by mutableStateOf(read())

        init {
            reloads += { state = read() }
        }

        override fun getValue(thisRef: Any?, property: KProperty<*>): T = state
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
            state = value
            prefs.edit().apply { write(value) }.apply()
        }
    }
}
