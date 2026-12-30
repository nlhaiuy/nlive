package com.nlhaiuy.nlive.data

import android.content.Context

/** 关注列表，只存在本机。条目格式为“平台:房间号”。 */
class Follows(context: Context) {
    private val prefs = context.getSharedPreferences("live", Context.MODE_PRIVATE)

    fun load(): List<String> =
        prefs.getString("follows", "").orEmpty().split(",").filter { it.isNotEmpty() }
            .map { if (':' in it) it else "bili:$it" } // 兼容旧版只有 B站房间号的记录

    /** entry -> 分组名。 */
    fun groups(): Map<String, String> {
        val json = org.json.JSONObject(prefs.getString("groups", "{}").orEmpty().ifEmpty { "{}" })
        return json.keys().asSequence().associateWith { json.getString(it) }
    }

    fun setGroup(entry: String, group: String): Map<String, String> {
        val new = groups().toMutableMap()
        if (group.isBlank()) new.remove(entry) else new[entry] = group.trim()
        prefs.edit().putString("groups", org.json.JSONObject(new as Map<*, *>).toString()).apply()
        return new
    }

    /** 改分组名；新名称留空表示解散该分组。 */
    fun renameGroup(old: String, new: String): Map<String, String> {
        val result = groups().toMutableMap()
        result.filterValues { it == old }.keys.toList().forEach {
            if (new.isBlank()) result.remove(it) else result[it] = new.trim()
        }
        prefs.edit().putString("groups", org.json.JSONObject(result as Map<*, *>).toString()).apply()
        return result
    }

    fun addAll(entries: List<String>): List<String> {
        val new = (load() + entries).distinct()
        prefs.edit().putString("follows", new.joinToString(",")).apply()
        return new
    }

    fun toggle(entry: String): List<String> {
        val old = load()
        val new = if (entry in old) old - entry else listOf(entry) + old
        prefs.edit().putString("follows", new.joinToString(",")).apply()
        return new
    }
}
