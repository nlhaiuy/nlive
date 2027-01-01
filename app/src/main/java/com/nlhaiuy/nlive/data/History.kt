package com.nlhaiuy.nlive.data

import android.content.Context
import com.nlhaiuy.nlive.platform.Room
import org.json.JSONArray
import org.json.JSONObject

/** 观看历史，最多 50 条，只存在本机。entry 格式为“平台:房间号”。 */
class History(context: Context) {
    private val prefs = context.getSharedPreferences("live", Context.MODE_PRIVATE)

    fun load(): List<Pair<String, Room>> {
        val array = JSONArray(prefs.getString("history", "[]"))
        return (0 until array.length()).map {
            val item = array.getJSONObject(it)
            val entry = item.getString("k")
            entry to Room(
                entry.substringAfter(':'), item.optString("a"), item.optString("t"), false, item.optString("c"),
                avatar = item.optString("f")
            )
        }
    }

    fun add(entry: String, room: Room): List<Pair<String, Room>> =
        save((listOf(entry to room) + load().filter { it.first != entry }).take(50))

    fun remove(entry: String): List<Pair<String, Room>> = save(load().filter { it.first != entry })

    fun clear(): List<Pair<String, Room>> = save(emptyList())

    private fun save(items: List<Pair<String, Room>>): List<Pair<String, Room>> {
        val array = JSONArray()
        items.forEach { (entry, room) ->
            array.put(
                JSONObject().put("k", entry).put("a", room.anchor).put("t", room.title).put("c", room.cover).put("f", room.avatar)
            )
        }
        prefs.edit().putString("history", array.toString()).apply()
        return items
    }
}
