package com.nlhaiuy.nlive.data

import android.content.Context
import org.json.JSONObject

private val strings = listOf("follows", "groups", "history", "dm_blocked")
private val floats = listOf("dm_size", "dm_opacity", "dm_speed", "dm_area", "dm_top", "dm_stroke")

/** 备份关注、分组、历史和弹幕设置，不含登录信息。 */
object Backup {
    fun export(context: Context): String {
        val prefs = context.getSharedPreferences("live", Context.MODE_PRIVATE)
        val json = JSONObject().put("app", "nlive")
        strings.forEach { key -> prefs.getString(key, null)?.let { json.put(key, it) } }
        floats.forEach { key -> if (prefs.contains(key)) json.put(key, prefs.getFloat(key, 0f).toDouble()) }
        return json.toString()
    }

    fun restore(context: Context, text: String) {
        val json = JSONObject(text)
        require(json.optString("app") == "nlive") { "不是 nlive 的备份文件" }
        val edit = context.getSharedPreferences("live", Context.MODE_PRIVATE).edit()
        strings.forEach { if (json.has(it)) edit.putString(it, json.getString(it)) }
        floats.forEach { if (json.has(it)) edit.putFloat(it, json.getDouble(it).toFloat()) }
        edit.apply()
    }
}
