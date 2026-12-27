package live.platform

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

/** 每个平台实现一次。列表、搜索、弹幕在后续版本加入。 */
interface LivePlatform {
    val name: String
    suspend fun play(roomId: String, quality: Int = 10000): PlayInfo
}
