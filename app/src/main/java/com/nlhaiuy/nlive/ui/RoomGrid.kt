@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.nlhaiuy.nlive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nlhaiuy.nlive.platform.Room

data class Card(val key: String, val room: Room, val label: String)

/** 封面卡片网格。传入 onMore 时标题旁显示操作按钮，长按卡片同样触发。 */
@Composable
fun RoomGrid(
    cards: List<Card>,
    onOpen: (Card) -> Unit,
    modifier: Modifier = Modifier,
    onMore: ((Card) -> Unit)? = null,
    moreIcon: ImageVector = Icons.Filled.MoreVert,
    onLoadMore: (() -> Unit)? = null,
    state: LazyGridState = rememberLazyGridState(),
    loadingMore: Boolean = false,
    onLongPress: ((Card) -> Unit)? = onMore
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(164.dp),
        state = state,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(cards, key = { it.key }) { card ->
            ElevatedCard(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).combinedClickable(
                    onClick = { onOpen(card) },
                    onLongClick = onLongPress?.let { { it(card) } }
                )
            ) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    AsyncImage(
                        model = card.room.cover.ifEmpty { null },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (card.room.viewers.isNotEmpty()) Surface(
                        color = Color(0x99000000),
                        contentColor = Color.White,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                    ) {
                        Text(
                            "人气 ${card.room.viewers}",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (card.label.isNotEmpty()) Surface(
                        color = if (card.room.isLive) MaterialTheme.colorScheme.primary else Color(0x99000000),
                        contentColor = if (card.room.isLive) MaterialTheme.colorScheme.onPrimary else Color.White,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
                    ) {
                        Text(
                            card.label,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                // 标题单独占一行，头像和主播名放下面，窄卡片上标题才显示得全
                Text(
                    card.room.title.ifEmpty { card.room.anchor },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp)
                )
                Row(
                    Modifier.height(36.dp).padding(bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Avatar(card.room, 24.dp, Modifier.padding(start = 10.dp))
                    Text(
                        card.room.anchor.ifEmpty { card.room.id },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                    )
                    if (onMore != null) IconButton(onClick = { onMore(card) }, modifier = Modifier.size(32.dp)) {
                        Icon(moreIcon, contentDescription = "操作", Modifier.size(18.dp))
                    }
                }
            }
        }
        // 滚到底部自动取下一页
        if (onLoadMore != null || loadingMore) item(span = { GridItemSpan(maxLineSpan) }) {
            if (onLoadMore != null) LaunchedEffect(cards.size) { onLoadMore() }
            Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
        }
    }
}
