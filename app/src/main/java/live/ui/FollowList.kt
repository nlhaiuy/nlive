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
import live.platform.platforms

private fun parse(entry: String): Pair<LivePlatform, String>? {
    val platform = platforms.firstOrNull { it.key == entry.substringBefore(':') } ?: return null
    return platform to entry.substringAfter(':')
}

/** 四个平台合并显示，开播的排在前面。 */
@Composable
fun FollowList(
    entries: List<String>,
    refreshKey: Int,
    onOpen: (LivePlatform, String) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var rooms by remember { mutableStateOf(emptyMap<String, Room>()) }

    LaunchedEffect(entries, refreshKey) {
        val limit = Semaphore(4)
        rooms = coroutineScope {
            entries.map { entry ->
                async {
                    limit.withPermit {
                        try {
                            parse(entry)?.let { (platform, id) -> entry to platform.room(id) }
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
        items(entries.sortedByDescending { rooms[it]?.isLive == true }, key = { it }) { entry ->
            val (platform, id) = parse(entry) ?: return@items
            val room = rooms[entry]
            ListItem(
                headlineContent = { Text("${platform.name} · ${room?.anchor?.ifEmpty { id } ?: id}") },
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
                trailingContent = { TextButton(onClick = { onRemove(entry) }) { Text("取消") } },
                modifier = Modifier.clickable { onOpen(platform, id) }
            )
        }
    }
}
