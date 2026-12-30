package com.nlhaiuy.nlive.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nlhaiuy.nlive.platform.Danmaku

/** 聊天列表，最新的在底部；醒目留言单独高亮。 */
@Composable
fun ChatList(messages: List<Danmaku>, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier.fillMaxWidth(),
        reverseLayout = true,
        contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(messages.asReversed()) { item ->
            if (item.price > 0) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text("${item.user} · ￥${item.price}", style = MaterialTheme.typography.labelLarge)
                        Text(item.text)
                    }
                }
            } else {
                Text(
                    if (item.user.isEmpty()) item.text else "${item.user}：${item.text}",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}
