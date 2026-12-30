@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.nlhaiuy.nlive.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/** mode：0 浅色 1 深色 2 跟随系统。动态取色需要安卓 12 及以上。 */
@Composable
fun isDark(mode: Int) = mode == 1 || (mode == 2 && isSystemInDarkTheme())

@Composable
fun LiveTheme(mode: Int, dynamic: Boolean, content: @Composable () -> Unit) {
    val dark = isDark(mode)
    val colors = if (dynamic && Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(LocalContext.current) else dynamicLightColorScheme(LocalContext.current)
    } else {
        if (dark) darkColorScheme() else lightColorScheme()
    }
    MaterialExpressiveTheme(colorScheme = colors, motionScheme = MotionScheme.expressive(), content = content)
}
