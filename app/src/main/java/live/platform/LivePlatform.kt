package live.platform

import kotlinx.coroutines.flow.Flow

data class Danmaku(val user: String, val text: String)

data class Stream(
    val url: String,
    val headers: Map<String, String>
)

data class Quality(val id: Int, val name: String)

data class PlayInfo(
    val current: Int,
    val qualities: List<Quality>,
    val lines: List<Stream>
)

data class Room(
    val id: String,
    val anchor: String,
    val title: String,
    val isLive: Boolean
)

/** 每个平台实现一次。列表、搜索在后续版本加入。 */
interface LivePlatform {
    val name: String
    suspend fun play(roomId: String, quality: Int = 10000): PlayInfo
    suspend fun room(roomId: String): Room
    fun danmaku(roomId: String): Flow<Danmaku>
}
