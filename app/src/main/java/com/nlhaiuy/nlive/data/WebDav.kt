package com.nlhaiuy.nlive.data

import android.content.Context
import com.nlhaiuy.nlive.platform.http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class DavAccount(val url: String, val user: String, val password: String)

/** 通过 WebDAV 在设备间同步备份文件。账号只存在本机，且只允许 https。 */
object WebDav {
    private fun prefs(context: Context) = context.getSharedPreferences("live", Context.MODE_PRIVATE)

    fun load(context: Context) = prefs(context).let {
        DavAccount(
            it.getString("dav_url", "").orEmpty(),
            it.getString("dav_user", "").orEmpty(),
            it.getString("dav_password", "").orEmpty()
        )
    }

    fun save(context: Context, account: DavAccount) {
        prefs(context).edit().putString("dav_url", account.url.trim())
            .putString("dav_user", account.user.trim()).putString("dav_password", account.password).apply()
    }

    private fun request(account: DavAccount): Request.Builder {
        require(account.url.startsWith("https://")) { "地址需要以 https:// 开头" }
        return Request.Builder()
            .url(account.url.trimEnd('/') + "/nlive-backup.json")
            .header("Authorization", Credentials.basic(account.user, account.password, Charsets.UTF_8))
    }

    suspend fun upload(context: Context) = withContext(Dispatchers.IO) {
        val body = Backup.export(context).toByteArray().toRequestBody()
        http.newCall(request(load(context)).put(body).build()).execute().use {
            check(it.isSuccessful) { "服务器返回 ${it.code}" }
        }
    }

    suspend fun download(context: Context) {
        val text = withContext(Dispatchers.IO) {
            http.newCall(request(load(context)).build()).execute().use {
                check(it.isSuccessful) { "服务器返回 ${it.code}" }
                it.body.string()
            }
        }
        Backup.restore(context, text)
    }
}
