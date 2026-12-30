package com.nlhaiuy.nlive.platform

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import java.io.ByteArrayInputStream

/** 监听网页聊天区新增的消息。 */
private const val OBSERVER = """
(function () {
  if (window.__nlive) return;
  window.__nlive = true;
  var seen = new WeakSet();
  new MutationObserver(function () {
    document.querySelectorAll('.webcast-chatroom___item').forEach(function (node) {
      if (seen.has(node)) return;
      seen.add(node);
      NliveChat.post(node.innerText || '');
    });
  }).observe(document.body, { childList: true, subtree: true });
})();
"""

/** 用后台网页打开直播间来读取弹幕，签名由网页自己完成。视频流会被拦掉以节省流量。 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
internal fun douyinDanmaku(context: Context, roomId: String): Flow<Danmaku> = callbackFlow {
    val web = WebView(context)
    web.settings.javaScriptEnabled = true
    web.settings.domStorageEnabled = true
    web.settings.userAgentString = DESKTOP_UA
    web.addJavascriptInterface(object {
        @JavascriptInterface
        fun post(text: String) {
            val flat = text.replace("\n", "").trim()
            val at = flat.indexOf('：')
            if (at > 0 && at < flat.length - 1) {
                trySend(Danmaku(flat.substring(0, at), flat.substring(at + 1)))
            }
        }
    }, "NliveChat")
    web.webViewClient = object : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            val path = request.url.path.orEmpty()
            val media = listOf(".flv", ".m3u8", ".ts", ".mp4", ".m4s").any { path.endsWith(it) }
            return if (media) WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0))) else null
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
            request.url.host?.endsWith("douyin.com") != true

        override fun onPageFinished(view: WebView, url: String) {
            view.evaluateJavascript(OBSERVER, null)
        }
    }
    web.layout(0, 0, 1280, 800)
    web.loadUrl("https://live.douyin.com/$roomId")
    awaitClose {
        web.stopLoading()
        web.destroy()
    }
}.flowOn(Dispatchers.Main.immediate)
