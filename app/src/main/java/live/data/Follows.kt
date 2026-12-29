package live.data

import android.content.Context

/** 关注的房间号，只存在本机。 */
class Follows(context: Context) {
    private val prefs = context.getSharedPreferences("live", Context.MODE_PRIVATE)

    fun load(): List<String> =
        prefs.getString("follows", "").orEmpty().split(",").filter { it.isNotEmpty() }

    fun toggle(roomId: String): List<String> {
        val old = load()
        val new = if (roomId in old) old - roomId else listOf(roomId) + old
        prefs.edit().putString("follows", new.joinToString(",")).apply()
        return new
    }
}
