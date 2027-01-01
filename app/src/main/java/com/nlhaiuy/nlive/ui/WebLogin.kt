package com.nlhaiuy.nlive.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.nlhaiuy.nlive.data.Account
import com.nlhaiuy.nlive.platform.DESKTOP_UA

/** 打开平台官方登录页，登录成功后取回本机的 Cookie。 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebLogin(account: Account, onDone: (String) -> Unit, onCancel: () -> Unit) {
    fun cookie() = CookieManager.getInstance().getCookie(account.cookieUrl).orEmpty()

    var page by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    BackHandler(enabled = canGoBack) { page?.goBack() }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onCancel) { Text("关闭") }
            Text("登录${account.name}", Modifier.weight(1f))
            // 自动识别不到时手动确认
            TextButton(onClick = { if (account.marker in cookie()) onDone(cookie()) }) { Text("我已登录") }
        }
        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    if (account.desktop) {
                        settings.userAgentString = DESKTOP_UA
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                    }
                    webViewClient = object : WebViewClient() {
                        private var done = false
                        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                            canGoBack = view.canGoBack()
                            check()
                        }
                        override fun onPageFinished(view: WebView, url: String) = check()
                        private fun check() {
                            val value = cookie()
                            if (!done && account.marker in value) {
                                done = true
                                onDone(value)
                            }
                        }
                    }
                    loadUrl(account.loginUrl)
                    page = this
                }
            },
            onRelease = { it.destroy() },
            modifier = Modifier.fillMaxSize()
        )
    }
}
