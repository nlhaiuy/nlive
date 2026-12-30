package com.nlhaiuy.nlive.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/** 在 B站官方登录页登录，登录成功后只取回本机的登录 Cookie。 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BiliLogin(onDone: (String) -> Unit, onCancel: () -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TextButton(onClick = onCancel) { Text("关闭") }
        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = object : WebViewClient() {
                        private var done = false
                        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) = check()
                        override fun onPageFinished(view: WebView, url: String) = check()
                        private fun check() {
                            val cookie = CookieManager.getInstance().getCookie("https://www.bilibili.com").orEmpty()
                            if (!done && "SESSDATA=" in cookie) {
                                done = true
                                onDone(cookie)
                            }
                        }
                    }
                    loadUrl("https://passport.bilibili.com/h5-app/passport/login")
                }
            },
            onRelease = { it.destroy() },
            modifier = Modifier.fillMaxSize()
        )
    }
}
