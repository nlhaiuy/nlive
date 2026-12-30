package com.nlhaiuy.nlive.platform

import kotlinx.coroutines.flow.Flow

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
    val startedAt: Long = 0 // 开播时间（秒），未知为 0
)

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
