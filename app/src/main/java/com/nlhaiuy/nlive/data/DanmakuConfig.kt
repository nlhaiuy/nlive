package com.nlhaiuy.nlive.data

import android.content.Context

data class DanmakuConfig(
    val size: Float = 16f,
    val opacity: Float = 1f,
    val speed: Float = 1f,
    val area: Float = 0.6f,
    val blocked: String = ""
) {
    /** 屏蔽词用空格或逗号分隔。 */
    val words: List<String> get() = blocked.split(' ', ',', '，').filter { it.isNotBlank() }

    fun save(context: Context) {
        context.getSharedPreferences("live", Context.MODE_PRIVATE).edit()
            .putFloat("dm_size", size).putFloat("dm_opacity", opacity).putFloat("dm_speed", speed)
            .putFloat("dm_area", area).putString("dm_blocked", blocked).apply()
    }

    companion object {
        fun load(context: Context): DanmakuConfig {
            val prefs = context.getSharedPreferences("live", Context.MODE_PRIVATE)
            return DanmakuConfig(
                prefs.getFloat("dm_size", 16f), prefs.getFloat("dm_opacity", 1f), prefs.getFloat("dm_speed", 1f),
                prefs.getFloat("dm_area", 0.6f), prefs.getString("dm_blocked", "").orEmpty()
            )
        }
    }
}
