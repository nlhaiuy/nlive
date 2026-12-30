package live.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import live.platform.Room

/** 推荐和搜索结果。 */
@Composable
fun RoomList(rooms: List<Room>, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxWidth()) {
        items(rooms) { room ->
            ListItem(
                headlineContent = { Text(room.anchor) },
                supportingContent = { Text(if (room.isLive) room.title else "未开播", maxLines = 1) },
                modifier = Modifier.clickable { onOpen(room.id) }
            )
        }
    }
}
