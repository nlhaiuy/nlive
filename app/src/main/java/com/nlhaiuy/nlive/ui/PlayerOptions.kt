package com.nlhaiuy.nlive.ui

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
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
            Title("清晰度")
            Choices(info.qualities, { it.id == info.current }, { it.name }, { onQuality(it.id) })
        }
        if (lineCount > 1) {
            Title("线路")
            Choices((0 until lineCount).toList(), { it == line }, { "线路${it + 1}" }, onLine)
        }
        var log by remember { mutableStateOf(false) }
        TextButton(onClick = { log = true }) { Text("卡顿了？看播放日志") }
        if (log) LogDialog { log = false }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Title("弹幕", Modifier.weight(1f))
            // 只复位外观，屏蔽词保留
            TextButton(onClick = { onConfig(DanmakuConfig(blocked = config.blocked)) }) { Text("恢复默认") }
        }
        SliderRow("字号", "${config.size.toInt()}", config.size, 12f..28f) { onConfig(config.copy(size = it)) }
        SliderRow("不透明度", "${(config.opacity * 100).toInt()}%", config.opacity, 0.2f..1f) {
            onConfig(config.copy(opacity = it))
        }
        SliderRow("速度", "${"%.1f".format(config.speed)}x", config.speed, 0.5f..2f) { onConfig(config.copy(speed = it)) }
        SliderRow("显示区域", "${(config.area * 100).toInt()}%", config.area, 0.25f..1f) {
            onConfig(config.copy(area = it))
        }
        SliderRow("顶部留白", "${(config.top * 100).toInt()}%", config.top, 0f..0.5f) { onConfig(config.copy(top = it)) }
        SliderRow("描边", "%.1f".format(config.stroke), config.stroke, 0f..2.5f) { onConfig(config.copy(stroke = it)) }
        SwitchRow("合并重复弹幕", config.merge) { onConfig(config.copy(merge = it)) }
        SwitchRow("加粗", config.bold) { onConfig(config.copy(bold = it)) }
        SwitchRow("彩色弹幕", config.colorful) { onConfig(config.copy(colorful = it)) }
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

@Composable
private fun Title(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(top = 8.dp, bottom = 4.dp)
    )
}

/** 名称、滑块、数值排在一行。 */
@Composable
private fun SliderRow(
    name: String,
    text: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.width(72.dp), style = MaterialTheme.typography.bodyMedium)
        ValueSlider(value, onChange, valueRange = range, modifier = Modifier.weight(1f))
        Text(text, Modifier.width(48.dp), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End)
    }
}

@Composable
private fun SwitchRow(name: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked, onCheckedChange = null)
    }
    Spacer(Modifier.height(12.dp))
}
