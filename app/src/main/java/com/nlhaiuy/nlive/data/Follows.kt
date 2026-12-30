package com.nlhaiuy.nlive.data

import android.content.Context

/** 关注列表，只存在本机。条目格式为“平台:房间号”。 */
class Follows(context: Context) {
    private val prefs = context.getSharedPreferences("live", Context.MODE_PRIVATE)

    fun load(): List<String> =
        prefs.getString("follows", "").orEmpty().split(",").filter { it.isNotEmpty() }
            .map { if (':' in it) it else "bili:$it" } // 兼容旧版只有 B站房间号的记录

    fun toggle(entry: String): List<String> {
        val old = load()
        val new = if (entry in old) old - entry else listOf(entry) + old
        prefs.edit().putString("follows", new.joinToString(",")).apply()
        return new
    }
}
