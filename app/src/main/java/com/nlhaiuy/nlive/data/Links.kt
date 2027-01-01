package com.nlhaiuy.nlive.data

import com.nlhaiuy.nlive.platform.DESKTOP_UA
import com.nlhaiuy.nlive.platform.LivePlatform
import com.nlhaiuy.nlive.platform.http
import com.nlhaiuy.nlive.platform.platforms
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

private val patterns = listOf(
    "bili" to Regex("live\\.bilibili\\.com/(?:h5/|blanc/)?(\\d+)"),
    "douyu" to Regex("douyu\\.com/(?:topic/[^?\\s]*\\?(?:[^\\s#]*&)?rid=)?(\\d+)"),
    "huya" to Regex("huya\\.com/([A-Za-z0-9_]+)"),
    "douyin" to Regex("live\\.douyin\\.com/([A-Za-z0-9_.]+)")
)

private val shortLink = Regex("https?://(?:b23\\.tv|v\\.douyin\\.com)/[\\w-]+/?")
private val reflow = Regex("webcast/reflow/(\\d+)")

private fun match(text: String): Pair<LivePlatform, String>? {
    for ((key, pattern) in patterns) {
        val id = pattern.find(text)?.groupValues?.get(1) ?: continue
        return platforms.first { it.key == key } to id
    }
    return null
}

private fun open(url: String) = http.newCall(Request.Builder().url(url).header("User-Agent", DESKTOP_UA).build()).execute()

/** 从链接或分享文案里识别平台和房间号，支持 b23.tv 和抖音短链接。 */
suspend fun resolveLink(text: String): Pair<LivePlatform, String>? = withContext(Dispatchers.IO) {
    match(text)?.let { return@withContext it }
    val short = shortLink.find(text)?.value ?: return@withContext null
    val target = open(short).use { it.request.url.toString() }
    match(target)?.let { return@withContext it }
    // 抖音分享链接指向一次性房间号，需要换成固定的网页房间号
    val roomId = reflow.find(target)?.groupValues?.get(1) ?: return@withContext null
    val body = open(
        "https://webcast.amemv.com/webcast/room/reflow/info/?type_id=0&live_id=1&room_id=$roomId&app_id=6383"
    ).use { it.body.string() }
    val webId = JSONObject(body).getJSONObject("data").getJSONObject("room").getJSONObject("owner").getString("web_rid")
    platforms.first { it.key == "douyin" } to webId
}
