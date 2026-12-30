package com.nlhaiuy.nlive.data

import android.content.Context
import org.json.JSONArray

/** 最近 10 个搜索词。 */
class SearchHistory(context: Context) {
    private val prefs = context.getSharedPreferences("live", Context.MODE_PRIVATE)

    fun load(): List<String> {
        val array = JSONArray(prefs.getString("searches", "[]"))
        return (0 until array.length()).map { array.getString(it) }
    }

    fun add(text: String) = save((listOf(text) + (load() - text)).take(10))

    fun clear() = save(emptyList())

    private fun save(items: List<String>): List<String> {
        prefs.edit().putString("searches", JSONArray(items).toString()).apply()
        return items
    }
}
