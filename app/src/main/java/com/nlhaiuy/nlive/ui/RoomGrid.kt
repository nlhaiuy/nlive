@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.nlhaiuy.nlive.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Favorite
import com.nlhaiuy.nlive.R
import androidx.compose.ui.res.painterResource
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

data class Card(val key: String, val room: Room, val label: String, val followed: Boolean = false, val status: String = "")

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
                    if (card.followed) Icon(
                        Icons.Filled.Favorite, "已关注",
                        Modifier.align(Alignment.TopStart).padding(8.dp).size(16.dp),
                        tint = Color.White
                    )
                    // 底部一条渐变，图标和字直接压在上面
                    Row(
                        Modifier.align(Alignment.BottomStart).fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xA6000000))))
                            .padding(start = 8.dp, end = 8.dp, top = 14.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompositionLocalProvider(LocalContentColor provides Color.White) {
                            if (card.room.viewers.isNotEmpty()) {
                                Icon(painterResource(R.drawable.ic_hot), "人气", Modifier.padding(end = 3.dp).size(12.dp))
                                Text(card.room.viewers, style = MaterialTheme.typography.labelSmall)
                            }
                            if (card.status.isNotEmpty()) Text(card.status, style = MaterialTheme.typography.labelSmall)
                            Spacer(Modifier.weight(1f))
                            Text(card.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                }
                // 头像占标题和主播名两行
                Row(
                    Modifier.padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Avatar(card.room, 36.dp)
                    Column(Modifier.weight(1f).padding(start = 8.dp)) {
                        Text(
                            card.room.title.ifEmpty { card.room.anchor },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(Modifier.height(20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                card.room.anchor.ifEmpty { card.room.id },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            // 只占一行高，点击范围仍会自动放大
                            if (onMore != null) Icon(
                                moreIcon,
                                contentDescription = "操作",
                                modifier = Modifier.clickable { onMore(card) }.padding(horizontal = 4.dp).size(16.dp),
                                tint = MaterialTheme.colorScheme.outline
                            )
                        }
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
