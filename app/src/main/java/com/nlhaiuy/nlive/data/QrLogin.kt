package com.nlhaiuy.nlive.data

import com.nlhaiuy.nlive.platform.DESKTOP_UA
import com.nlhaiuy.nlive.platform.encode
import com.nlhaiuy.nlive.platform.http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject

sealed interface QrResult {
    data object Waiting : QrResult
    data object Scanned : QrResult
    data object Expired : QrResult
    data class Done(val cookie: String) : QrResult
}

/** 一次扫码登录。content 是二维码内容，poll 查询扫码进度。 */
class QrSession(val content: String, val poll: suspend () -> QrResult)

/** 支持原生二维码的平台；抖音使用官方网页上的二维码。 */
val qrPlatforms = setOf("bili", "douyu", "huya")

suspend fun startQrLogin(account: Account): QrSession = withContext(Dispatchers.IO) {
    when (account.key) {
        "bili" -> bili(account)
        "douyu" -> douyu(account)
        "huya" -> huya(account)
        else -> error("不支持扫码登录")
    }
}

// 登录回调不跟随跳转，否则会丢掉中途下发的 Cookie
private val client = http.newBuilder().followRedirects(false).build()

private fun call(request: Request.Builder): Pair<Response, String> =
    client.newCall(request.header("User-Agent", DESKTOP_UA).build()).execute().use {
        check(it.isSuccessful || it.isRedirect) { "请求失败 ${it.code}" }
        it to it.body.string()
    }

private fun cookies(vararg responses: Response): Map<String, String> {
    val result = LinkedHashMap<String, String>()
    responses.flatMap { it.headers("set-cookie") }.forEach {
        val pair = it.substringBefore(';')
        val value = pair.substringAfter('=', "")
        if (value.isNotEmpty()) result[pair.substringBefore('=').trim()] = value
    }
    return result
}

private fun done(account: Account, values: Map<String, String>): QrResult {
    val cookie = values.entries.joinToString("; ") { "${it.key}=${it.value}" }
    check(account.marker in cookie) { "登录成功但没有拿到凭据，请改用网页登录" }
    return QrResult.Done(cookie)
}

private fun bili(account: Account): QrSession {
    val base = "https://passport.bilibili.com/x/passport-login/web/qrcode"
    val data = JSONObject(call(Request.Builder().url("$base/generate")).second).getJSONObject("data")
    val key = data.getString("qrcode_key")
    return QrSession(data.getString("url")) {
        withContext(Dispatchers.IO) {
            val (response, body) = call(Request.Builder().url("$base/poll?qrcode_key=${encode(key)}"))
            when (val code = JSONObject(body).getJSONObject("data").getInt("code")) {
                86101 -> QrResult.Waiting
                86090 -> QrResult.Scanned
                86038 -> QrResult.Expired
                0 -> done(account, cookies(response))
                else -> error("登录失败 $code")
            }
        }
    }
}

private fun douyu(account: Account): QrSession {
    fun request(url: String) = Request.Builder().url(url)
        .header("Referer", account.loginUrl)
        .header("X-Requested-With", "XMLHttpRequest")

    val generate = request("https://passport.douyu.com/scan/generateCode")
        .header("Origin", "https://passport.douyu.com")
        .post(FormBody.Builder().add("client_id", "1").add("isMultiAccount", "0").build())
    val json = JSONObject(call(generate).second)
    check(json.optInt("error", -1) == 0) { "获取二维码失败" }
    val data = json.getJSONObject("data")
    val code = data.getString("code")
    return QrSession(data.getString("url")) {
        withContext(Dispatchers.IO) {
            val time = System.currentTimeMillis()
            val (response, body) = call(
                request("https://passport.douyu.com/japi/scan/auth?time=$time&code=${encode(code)}")
            )
            val result = JSONObject(body)
            when (val status = result.getInt("error")) {
                -2 -> QrResult.Waiting
                1 -> QrResult.Scanned
                -1 -> QrResult.Expired
                0 -> {
                    val url = result.getJSONObject("data").getString("url")
                    // 只向斗鱼官网回调
                    check(url.startsWith("https://www.douyu.com/")) { "登录回调地址异常" }
                    val (callback, _) = call(request("$url&callback=appClient_json_callback"))
                    done(account, cookies(response, callback))
                }
                else -> error("登录失败 $status")
            }
        }
    }
}

private fun huya(account: Account): QrSession {
    val origin = "https://udblgn.huya.com"
    val session = System.currentTimeMillis().toString()
    fun request(path: String, uri: String, data: JSONObject): Request.Builder {
        val body = JSONObject()
            .put("uri", uri).put("version", "2.2").put("context", "WB---").put("appId", "5002")
            .put("lcid", "2052").put("byPass", "3").put("sdid", session)
            .put("requestId", System.currentTimeMillis().toString()).put("data", data)
        return Request.Builder().url("$origin/qrLgn/$path")
            .header("Origin", origin)
            .header("Referer", "$origin/")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
    }

    val (response, body) = call(request("getQrId", "70001", JSONObject()))
    val json = JSONObject(body)
    check(json.optInt("returnCode", -1) == 0) { "获取二维码失败" }
    val id = json.getJSONObject("data").getString("qrId")
    val binding = cookies(response)["web_qrlogin_confirm_id"] ?: error("获取二维码失败")
    return QrSession("https://aq.huya.com/r/confirm.html?k=${encode(id)}&id") {
        withContext(Dispatchers.IO) {
            val data = JSONObject().put("qrId", id).put("remember", "0").put("behavior", "")
                .put("page", "https://www.huya.com/")
            val (reply, text) = call(
                request("tryQrLogin", "70003", data).header("Cookie", "web_qrlogin_confirm_id=$binding")
            )
            val result = JSONObject(text)
            check(result.optInt("returnCode", -1) == 0) { "登录失败" }
            when (val stage = result.getJSONObject("data").getInt("stage")) {
                0, 4 -> QrResult.Waiting
                1 -> QrResult.Scanned
                5, 6 -> QrResult.Expired
                2, 3 -> done(account, cookies(reply))
                else -> error("登录已取消 $stage")
            }
        }
    }
}
