package com.nlhaiuy.nlive.ui

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nlhaiuy.nlive.platform.Room
import kotlinx.coroutines.Job

/** 一个房间列表。推荐和搜索按平台各留一份，切换页面或看完直播回来还在原处。 */
class Listing {
    var title by mutableStateOf("")
    var message by mutableStateOf("")
    var results by mutableStateOf(emptyList<Room>())
    var page by mutableIntStateOf(1)
    var hasMore by mutableStateOf(false)
    var refreshing by mutableStateOf(false) // 下拉刷新中，旧内容保留
    var failedPage = 1
    var grid by mutableStateOf(LazyGridState())
    var loader: (suspend (Int) -> List<Room>)? = null
    var paged = false
    var query = "" // 搜索结果对应的关键词
    var job: Job? = null
    var loadedAt = 0L
}
