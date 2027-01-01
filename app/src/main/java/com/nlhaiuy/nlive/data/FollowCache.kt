package com.nlhaiuy.nlive.data

import android.content.Context
import com.nlhaiuy.nlive.platform.Room
import org.json.JSONObject

/** 关注主播的名字、头像和封面留一份在本机，打开应用时不用等接口就能显示。开播状态不缓存。 */
class FollowCache(context: Context) {
    private val prefs = context.getSharedPreferences("live", Context.MODE_PRIVATE)

    fun load(): Map<String, Room> = runCatching {
        val all = JSONObject(prefs.getString(KEY, "{}").orEmpty())
        all.keys().asSequence().associateWith { entry ->
            val item = all.getJSONObject(entry)
            Room(
                entry.substringAfter(':'), item.optString("a"), item.optString("t"), false,
                item.optString("c"), avatar = item.optString("f")
            )
        }
    }.getOrDefault(emptyMap())

    fun save(rooms: Map<String, Room>) {
        val all = JSONObject()
        rooms.forEach { (entry, room) ->
            all.put(entry, JSONObject().put("a", room.anchor).put("t", room.title).put("c", room.cover).put("f", room.avatar))
        }
        prefs.edit().putString(KEY, all.toString()).apply()
    }

    private companion object {
        const val KEY = "follow_cache"
    }
}
