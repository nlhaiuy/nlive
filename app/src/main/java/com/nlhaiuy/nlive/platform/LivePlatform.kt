package com.nlhaiuy.nlive.platform

import kotlinx.coroutines.flow.Flow
import java.util.Locale

/** 弹幕连上时发出的信号，只用来更新状态，不显示。 */
val DANMAKU_CONNECTED get() = Danmaku("", "弹幕已连接")

/** color 为 0xRRGGBB，0 表示默认颜色。 */
data class Danmaku(val user: String, val text: String, val price: Int = 0, val color: Int = 0)

data class Stream(val url: String, val headers: Map<String, String>)

data class Quality(val id: Int, val name: String)

data class PlayInfo(val current: Int, val qualities: List<Quality>, val lines: List<Stream>)

data class Room(
    val id: String,
    val anchor: String,
    val title: String,
    val isLive: Boolean,
    val cover: String = "",
    val startedAt: Long = 0, // 开播时间（秒），未知为 0
    val avatar: String = "",
    val viewers: String = "" // 人气，已经是可直接显示的文字
)

/** 把人数写成“1.2万”这样的短格式。接口给的本来就是文字时原样返回，0 返回空。 */
fun popularity(raw: String): String {
    val count = raw.toLongOrNull() ?: return raw
    fun short(unit: Long, name: String) = "%.1f".format(Locale.US, count.toDouble() / unit).removeSuffix(".0") + name
    return when {
        count <= 0 -> ""
        count >= 100_000_000 -> short(100_000_000, "亿")
        count >= 10_000 -> short(10_000, "万")
        else -> raw
    }
}

data class Category(val id: String, val name: String, val group: String)

/** 每个直播平台实现一次。 */
interface LivePlatform {
    val key: String
    val name: String
    val canSearch: Boolean get() = true
    val hasDanmaku: Boolean get() = true

    val paged: Boolean get() = true
    val hasCategories: Boolean get() = true

    suspend fun recommend(page: Int = 1): List<Room>
    suspend fun search(keyword: String, page: Int = 1): List<Room>
    suspend fun categories(): List<Category> = emptyList()
    suspend fun categoryRooms(category: Category, page: Int = 1): List<Room> = emptyList()
    suspend fun room(roomId: String): Room

    /** quality 为 null 时取默认的最高清晰度。 */
    suspend fun play(roomId: String, quality: Int? = null): PlayInfo
    fun danmaku(roomId: String): Flow<Danmaku>
}

val platforms: List<LivePlatform> = listOf(Bilibili, Douyu, Huya, Douyin)

/** 按用户保存的顺序排列，order 是逗号分隔的平台 key。 */
fun orderedPlatforms(order: String): List<LivePlatform> {
    val keys = order.split(',')
    return platforms.sortedBy { platform -> keys.indexOf(platform.key).let { if (it < 0) keys.size else it } }
}
