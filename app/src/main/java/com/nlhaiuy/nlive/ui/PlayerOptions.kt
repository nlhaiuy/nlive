package com.nlhaiuy.nlive.ui

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nlhaiuy.nlive.data.DanmakuConfig
import com.nlhaiuy.nlive.platform.PlayInfo

/** 清晰度、线路、弹幕设置。竖屏放在底部面板，全屏放在右侧面板。 */
@Composable
fun PlayerOptions(
    info: PlayInfo?,
    onQuality: (Int) -> Unit,
    lineCount: Int,
    line: Int,
    onLine: (Int) -> Unit,
    config: DanmakuConfig,
    onConfig: (DanmakuConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
        if (info != null && info.qualities.isNotEmpty()) {
            Text("清晰度", style = MaterialTheme.typography.titleMedium)
            Choices(info.qualities, { it.id == info.current }, { it.name }, { onQuality(it.id) })
        }
        if (lineCount > 1) {
            Text("线路", style = MaterialTheme.typography.titleMedium)
            Choices((0 until lineCount).toList(), { it == line }, { "线路${it + 1}" }, onLine)
        }
        Text("弹幕字号 ${config.size.toInt()}", Modifier.padding(top = 12.dp))
        ValueSlider(config.size, { onConfig(config.copy(size = it)) }, valueRange = 12f..28f)
        Text("不透明度 ${(config.opacity * 100).toInt()}%")
        ValueSlider(config.opacity, { onConfig(config.copy(opacity = it)) }, valueRange = 0.2f..1f)
        Text("滚动速度 ${"%.1f".format(config.speed)}x")
        ValueSlider(config.speed, { onConfig(config.copy(speed = it)) }, valueRange = 0.5f..2f)
        Text("显示区域 ${(config.area * 100).toInt()}%")
        ValueSlider(config.area, { onConfig(config.copy(area = it)) }, valueRange = 0.25f..1f)
        Text("顶部留白 ${(config.top * 100).toInt()}%")
        ValueSlider(config.top, { onConfig(config.copy(top = it)) }, valueRange = 0f..0.5f)
        Text("描边粗细 ${"%.1f".format(config.stroke)}")
        ValueSlider(config.stroke, { onConfig(config.copy(stroke = it)) }, valueRange = 0f..2.5f)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("过滤屏幕上的重复弹幕", Modifier.weight(1f))
            Switch(config.merge, { onConfig(config.copy(merge = it)) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("弹幕加粗", Modifier.weight(1f))
            Switch(config.bold, { onConfig(config.copy(bold = it)) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("彩色弹幕", Modifier.weight(1f))
            Switch(config.colorful, { onConfig(config.copy(colorful = it)) })
        }
        val blocked = rememberTextFieldState(config.blocked)
        val latest by rememberUpdatedState(config)
        val save by rememberUpdatedState(onConfig)
        LaunchedEffect(blocked) {
            snapshotFlow { blocked.text.toString() }.collect {
                if (it != latest.blocked) save(latest.copy(blocked = it))
            }
        }
        OutlinedTextField(
            state = blocked,
            label = { Text("屏蔽词（空格或逗号分隔，/正则/）") },
            modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)
        )
    }
}
