package com.nlhaiuy.nlive.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nlhaiuy.nlive.data.DanmakuConfig

/** 播放页的“更多”面板：线路、定时关闭、弹幕设置。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerOptions(
    lineCount: Int,
    line: Int,
    onLine: (Int) -> Unit,
    sleepMinutes: Int,
    onSleep: (Int) -> Unit,
    config: DanmakuConfig,
    onConfig: (DanmakuConfig) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
            if (lineCount > 1) {
                Text("线路", style = MaterialTheme.typography.titleMedium)
                Choices((0 until lineCount).toList(), { it == line }, { "线路${it + 1}" }, onLine)
            }
            Text("定时关闭", style = MaterialTheme.typography.titleMedium)
            Choices(listOf(0, 15, 30, 60, 90), { it == sleepMinutes }, { if (it == 0) "关" else "${it}分" }, onSleep)

            Text("弹幕字号 ${config.size.toInt()}", Modifier.padding(top = 12.dp))
            Slider(config.size, { onConfig(config.copy(size = it)) }, valueRange = 12f..28f)
            Text("不透明度 ${(config.opacity * 100).toInt()}%")
            Slider(config.opacity, { onConfig(config.copy(opacity = it)) }, valueRange = 0.2f..1f)
            Text("滚动速度 ${"%.1f".format(config.speed)}x")
            Slider(config.speed, { onConfig(config.copy(speed = it)) }, valueRange = 0.5f..2f)
            Text("显示区域 ${(config.area * 100).toInt()}%")
            Slider(config.area, { onConfig(config.copy(area = it)) }, valueRange = 0.25f..1f)
            OutlinedTextField(
                value = config.blocked,
                onValueChange = { onConfig(config.copy(blocked = it)) },
                label = { Text("屏蔽词（空格或逗号分隔）") },
                modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)
            )
        }
    }
}
