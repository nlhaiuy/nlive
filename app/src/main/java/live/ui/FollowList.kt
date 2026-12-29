package live.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import live.platform.LivePlatform
import live.platform.Room

/** 开播的排在前面。查询失败的房间保留号码，仍可点击或取消关注。 */
@Composable
fun FollowList(
    platform: LivePlatform,
    ids: List<String>,
    refreshKey: Int,
    onOpen: (String) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var rooms by remember { mutableStateOf(emptyMap<String, Room>()) }

    LaunchedEffect(ids, refreshKey) {
        val limit = Semaphore(4)
        rooms = coroutineScope {
            ids.map { id ->
                async {
                    limit.withPermit {
                        try {
                            id to platform.room(id)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            null
                        }
                    }
                }
            }.awaitAll().filterNotNull().toMap()
        }
    }

    LazyColumn(modifier.fillMaxWidth()) {
        items(ids.sortedByDescending { rooms[it]?.isLive == true }, key = { it }) { id ->
            val room = rooms[id]
            ListItem(
                headlineContent = { Text(room?.anchor ?: "房间 $id") },
                supportingContent = {
                    Text(
                        when {
                            room == null -> "状态未知"
                            room.isLive -> "直播中 · ${room.title}"
                            else -> "未开播"
                        },
                        maxLines = 1
                    )
                },
                trailingContent = { TextButton(onClick = { onRemove(id) }) { Text("取消") } },
                modifier = Modifier.clickable { onOpen(id) }
            )
        }
    }
}
