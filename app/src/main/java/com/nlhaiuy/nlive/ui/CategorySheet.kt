package com.nlhaiuy.nlive.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nlhaiuy.nlive.platform.Category
import com.nlhaiuy.nlive.platform.LivePlatform
import kotlinx.coroutines.CancellationException

/** 分区列表，按大类分组。 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun CategorySheet(platform: LivePlatform, onSelect: (Category) -> Unit, onDismiss: () -> Unit) {
    var categories by remember { mutableStateOf<List<Category>?>(null) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(platform) {
        try {
            categories = platform.categories()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "加载失败"
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        val list = categories
        when {
            error.isNotEmpty() -> Text(error, Modifier.padding(24.dp))
            list == null -> LoadingIndicator(Modifier.align(Alignment.CenterHorizontally).padding(24.dp))
            else -> LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                items(list.groupBy { it.group }.toList()) { (group, children) ->
                    Text(group, style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        children.forEach { child ->
                            AssistChip(onClick = { onSelect(child) }, label = { Text(child.name) })
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}
