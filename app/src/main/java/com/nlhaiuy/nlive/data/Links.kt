package com.nlhaiuy.nlive.data

import com.nlhaiuy.nlive.platform.LivePlatform
import com.nlhaiuy.nlive.platform.platforms

private val patterns = listOf(
    "bili" to Regex("live\\.bilibili\\.com/(?:h5/|blanc/)?(\\d+)"),
    "douyu" to Regex("douyu\\.com/(\\d+)"),
    "huya" to Regex("huya\\.com/([A-Za-z0-9_]+)"),
    "douyin" to Regex("live\\.douyin\\.com/([A-Za-z0-9_.]+)")
)

/** 从粘贴的直播间链接里识别平台和房间号。暂不支持短链接。 */
fun parseLink(text: String): Pair<LivePlatform, String>? {
    for ((key, pattern) in patterns) {
        val id = pattern.find(text)?.groupValues?.get(1) ?: continue
        return platforms.first { it.key == key } to id
    }
    return null
}
