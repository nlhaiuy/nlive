@file:OptIn(ExperimentalMaterial3Api::class)

package com.nlhaiuy.nlive.ui

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier

/** 外部持有数值的滑块。 */
@Composable
fun ValueSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier
) {
    val state = rememberSliderState(value = value, trackRange = valueRange)
    LaunchedEffect(value) { state.value = value }
    Slider(
        state = state,
        modifier = modifier,
        onValueChange = {
            state.value = it
            onValueChange(it)
        }
    )
}
