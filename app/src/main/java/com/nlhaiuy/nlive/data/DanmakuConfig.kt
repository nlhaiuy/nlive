package com.nlhaiuy.nlive.data

import android.content.Context

data class DanmakuConfig(
    val size: Float = 16f,
    val opacity: Float = 1f,
    val speed: Float = 1f,
    val area: Float = 0.6f,
    val blocked: String = "",
    val top: Float = 0f,
    val bold: Boolean = false,
    val colorful: Boolean = true,
    val stroke: Float = 1.2f,
    val merge: Boolean = true
) {
    private val rules by lazy {
        // 用空格或逗号分隔；/.../ 按正则处理
        Regex("/[^/]+/|[^\\s,，]+").findAll(blocked).mapNotNull { match ->
            val word = match.value
            if (word.length > 2 && word.startsWith('/') && word.endsWith('/')) {
                runCatching { Regex(word.substring(1, word.length - 1)) }.getOrNull()
            } else {
                Regex(Regex.escape(word), RegexOption.IGNORE_CASE)
            }
        }.toList()
    }

    fun blocks(text: String) = rules.any { it.containsMatchIn(text) }

    fun save(context: Context) {
        context.getSharedPreferences("live", Context.MODE_PRIVATE).edit()
            .putFloat("dm_size", size).putFloat("dm_opacity", opacity).putFloat("dm_speed", speed)
            .putFloat("dm_area", area).putString("dm_blocked", blocked)
            .putFloat("dm_top", top).putBoolean("dm_bold", bold)
            .putBoolean("dm_colorful", colorful)
            .putFloat("dm_stroke", stroke).putBoolean("dm_merge", merge).apply()
    }

    companion object {
        fun load(context: Context): DanmakuConfig {
            val prefs = context.getSharedPreferences("live", Context.MODE_PRIVATE)
            return DanmakuConfig(
                prefs.getFloat("dm_size", 16f), prefs.getFloat("dm_opacity", 1f), prefs.getFloat("dm_speed", 1f),
                prefs.getFloat("dm_area", 0.6f), prefs.getString("dm_blocked", "").orEmpty(),
                prefs.getFloat("dm_top", 0f), prefs.getBoolean("dm_bold", false),
                prefs.getBoolean("dm_colorful", true),
                prefs.getFloat("dm_stroke", 1.2f), prefs.getBoolean("dm_merge", true)
            )
        }
    }
}
