package com.nlhaiuy.nlive.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nlhaiuy.nlive.platform.Danmaku
import kotlinx.coroutines.launch

data class ChatItem(val id: Long, val message: Danmaku)

/** 聊天列表，最新的在底部。上滑时暂停自动滚动；醒目留言单独高亮。 */
@Composable
fun ChatList(
    items: List<ChatItem>,
    emptyText: String,
    textSize: Int,
    modifier: Modifier = Modifier,
    onLongPress: (Danmaku) -> Unit = {}
) {
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var paused by remember { mutableStateOf(false) }

    LaunchedEffect(state.isScrollInProgress) {
        if (!state.isScrollInProgress) paused = state.firstVisibleItemIndex > 0
    }
    LaunchedEffect(items.lastOrNull()?.id) {
        if (!paused && !state.isScrollInProgress && items.isNotEmpty()) state.scrollToItem(0)
    }

    Box(modifier.fillMaxSize()) {
        if (items.isEmpty()) Text(
            emptyText,
            Modifier.align(Alignment.Center),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LazyColumn(
            Modifier.fillMaxSize(),
            state = state,
            reverseLayout = true,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(items.asReversed(), key = { it.id }) { (_, item) ->
                if (item.price > 0) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            Modifier.fillMaxWidth()
                                .combinedClickable(onClick = {}, onLongClick = { onLongPress(item) })
                                .padding(10.dp)
                        ) {
                            Text("${item.user} · ￥${item.price}", style = MaterialTheme.typography.labelLarge)
                            Text(item.text, fontSize = textSize.sp)
                        }
                    }
                } else {
                    val name = MaterialTheme.colorScheme.primary
                    // 每条一个气泡，和相邻消息分得开
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        // 状态提示（没有用户名）不响应长按
                        modifier = if (item.user.isEmpty()) Modifier else Modifier.clip(RoundedCornerShape(14.dp))
                            .combinedClickable(onClick = {}, onLongClick = { onLongPress(item) })
                    ) {
                        Text(
                            // 名字和内容分开颜色，快速滚动时好找
                            buildAnnotatedString {
                                if (item.user.isNotEmpty()) withStyle(SpanStyle(color = name)) { append("${item.user}：") }
                                append(item.text)
                            },
                            fontSize = textSize.sp,
                            lineHeight = (textSize * 1.4f).sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
        if (paused) SmallExtendedFloatingActionButton(
            onClick = {
                paused = false
                scope.launch { state.scrollToItem(0) }
            },
            modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp)
        ) { Text("↓ 有新消息") }
    }
}
