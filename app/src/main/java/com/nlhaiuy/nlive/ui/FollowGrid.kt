package com.nlhaiuy.nlive.ui

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalContext
import com.nlhaiuy.nlive.data.FollowCache
import androidx.compose.ui.Modifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import com.nlhaiuy.nlive.platform.LivePlatform
import com.nlhaiuy.nlive.platform.Room
import com.nlhaiuy.nlive.platform.platforms

internal fun parseEntry(entry: String): Pair<LivePlatform, String>? {
    val platform = platforms.firstOrNull { it.key == entry.substringBefore(':') } ?: return null
    return platform to entry.substringAfter(':')
}

/** 上次查到的状态。从直播间返回时先用它，列表不会打乱顺序再跳一次。 */
private var lastRooms = emptyMap<String, Room>()

internal class FollowStatus(val rooms: Map<String, Room>, val loading: Boolean)

/** 并发查询关注房间的开播状态。 */
@Composable
internal fun rememberFollowRooms(
    entries: List<String>,
    refreshKey: Int,
    onLoaded: () -> Unit = {}
): FollowStatus {
    val context = LocalContext.current
    var rooms by remember { mutableStateOf(lastRooms) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(entries, refreshKey) {
        loading = true
        val limit = Semaphore(4)
        val found = mutableMapOf<String, Room>()
        coroutineScope {
            val queries = entries.map { entry ->
                launch {
                    limit.withPermit {
                        try {
                            parseEntry(entry)?.let { (platform, id) -> found[entry] = platform.room(id) }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            // 这次没查到的沿用上一次的结果
                        }
                    }
                }
            }
            // 个别平台很慢时，先把查到的显示出来，不让整个列表干等
            val early = launch {
                delay(2500)
                rooms = rooms + found
            }
            queries.joinAll()
            early.cancel()
        }
        rooms = rooms.filterKeys { it in entries } + found
        lastRooms = rooms
        // 这次没查到的保留原来缓存的名字和头像
        val cache = FollowCache(context)
        cache.save(cache.load().filterKeys { it in entries } + rooms)
        loading = false
        onLoaded()
    }
    return FollowStatus(rooms, loading)
}

/** 四个平台合并显示，开播的排在前面。 */
@Composable
fun FollowGrid(
    entries: List<String>,
    refreshKey: Int,
    query: String,
    onOpen: (LivePlatform, String) -> Unit,
    onMore: (String) -> Unit,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    onLoaded: () -> Unit = {}
) {
    val status = rememberFollowRooms(entries, refreshKey, onLoaded)
    val rooms = status.rooms

    val context = LocalContext.current
    val cached = remember { FollowCache(context).load() }
    val cards = entries.mapNotNull { entry ->
        val (platform, id) = parseEntry(entry) ?: return@mapNotNull null
        val room = rooms[entry]
        val state = when {
            room == null && status.loading -> " · 查询中"
            room == null -> " · 查询失败"
            room.isLive -> " · 直播中"
            else -> " · 未开播"
        }
        Card(entry, room ?: cached[entry] ?: Room(id, id, "", false), platform.name + state)
    }.filter { card ->
        query.isBlank() || listOf(card.room.anchor, card.room.title, card.key, card.label)
            .any { it.contains(query.trim(), ignoreCase = true) }
    }.sortedByDescending { it.room.isLive }

    // 网格默认跟着原来第一张卡片走，重新排序后会跟到下面去；这里让它留在原来的位置
    val order = cards.map { it.key }
    val previous = remember { mutableListOf<String>() }
    SideEffect {
        if (previous.isNotEmpty() && previous != order) {
            Snapshot.withoutReadObservation {
                state.requestScrollToItem(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset)
            }
        }
        previous.clear()
        previous.addAll(order)
    }

    RoomGrid(
        cards = cards,
        onOpen = { card -> parseEntry(card.key)?.let { onOpen(it.first, it.second) } },
        onMore = { onMore(it.key) },
        state = state,
        modifier = modifier
    )
}
