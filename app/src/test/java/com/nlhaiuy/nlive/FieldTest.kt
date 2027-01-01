package com.nlhaiuy.nlive

import com.nlhaiuy.nlive.platform.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FieldTest {
    private val wanted = Regex("face|avatar|^av$|online|^ol$|hot|count|watched|watch|popular|user_num|screenshot|cover|rs1|roomSrc|startTime|show_time|live_time", RegexOption.IGNORE_CASE)

    private fun walk(value: Any?, path: String, depth: Int = 0) {
        if (depth > 4) return
        when (value) {
            is JSONObject -> value.keys().forEach { k ->
                val v = value.opt(k)
                if (wanted.containsMatchIn(k)) println("FIELD $path.$k = ${v.toString().take(160)}")
                walk(v, "$path.$k", depth + 1)
            }
            is JSONArray -> if (value.length() > 0) walk(value.opt(0), "$path[0]", depth + 1)
        }
    }

    private fun dump(name: String, block: () -> Any?) {
        runCatching { walk(block(), name) }.onFailure { println("FIELD $name FAIL $it") }
    }

    @Test
    fun fields() {
        val headers = mapOf("User-Agent" to DESKTOP_UA, "Referer" to "https://live.bilibili.com/")
        fun obj(url: String, h: Map<String, String> = headers) = JSONObject(fetch(url, h))
        val buvid = obj("https://api.bilibili.com/x/frontend/finger/spi").getJSONObject("data").getString("b_3")
        val cookie = "buvid3=$buvid"
        var biliRoom = ""
        dump("bili.recommend") {
            val q = Bilibili.signed("page=1&page_size=30&platform=web&sort=online", cookie)
            Bilibili.get("/xlive/web-interface/v1/second/getListByArea?$q", cookie).also {
                biliRoom = it.getJSONArray("list").getJSONObject(0).getString("roomid")
            }
        }
        dump("bili.search") { Bilibili.get("https://api.bilibili.com/x/web-interface/search/type?search_type=live&keyword=%E9%9F%B3%E4%B9%90&page=1", cookie).getJSONObject("result") }
        dump("bili.category") { Bilibili.get("/room/v3/area/getRoomList?platform=web&parent_area_id=1&area_id=21&sort_type=online&page=1&page_size=30") }
        dump("bili.info") { val i = Bilibili.get("/room/v1/Room/room_init?id=$biliRoom"); Bilibili.get("/room/v1/Room/get_info?room_id=${i.getLong("room_id")}") }
        dump("bili.master") { val i = Bilibili.get("/room/v1/Room/room_init?id=$biliRoom"); Bilibili.get("/live_user/v1/Master/info?uid=${i.getLong("uid")}") }

        var douyuRoom = ""
        dump("douyu.recommend") { obj("https://www.douyu.com/japi/weblist/apinc/allpage/6/1").also { douyuRoom = it.getJSONObject("data").getJSONArray("rl").getJSONObject(0).getString("rid") } }
        dump("douyu.search") { obj("https://www.douyu.com/japi/search/api/searchShow?kw=%E9%9F%B3%E4%B9%90&page=1&pageSize=20").getJSONObject("data") }
        dump("douyu.category") { obj("https://www.douyu.com/gapi/rkc/directory/mixList/2_1/1").getJSONObject("data") }
        dump("douyu.room") { obj("https://www.douyu.com/betard/$douyuRoom") }

        var huyaRoom = ""
        dump("huya.list") { obj("https://www.huya.com/cache.php?m=LiveList&do=getLiveListByPage&tagAll=0&page=1").also { huyaRoom = it.getJSONObject("data").getJSONArray("datas").getJSONObject(0).getString("profileRoom") } }
        dump("huya.search") { obj("https://search.cdn.huya.com/?m=Search&do=getSearchContent&q=%E9%9F%B3%E4%B9%90&uid=0&v=1&typ=-5&livestate=0&rows=20&start=0").getJSONObject("response").getJSONObject("1") }
        dump("huya.room") { obj("https://mp.huya.com/cache.php?m=Live&do=profileRoom&roomid=$huyaRoom").getJSONObject("data") }

        var douyinRoom = ""
        dump("douyin.feed") {
            val feed = fetch("https://live.douyin.com/webcast/feed/?aid=6383&app_name=douyin_web&need_map=1&is_draw=1&inner_from_drawer=0&enter_source=web_homepage_hot_web_live_card&source_key=web_homepage_hot_web_live_card",
                mapOf("Referer" to "https://live.douyin.com/", "User-Agent" to DESKTOP_UA, "Cookie" to "__ac_nonce=0123456789abcdef01234"))
            JSONObject(feed).also { douyinRoom = it.getJSONArray("data").getJSONObject(0).getJSONObject("data").getJSONObject("owner").getString("web_rid") }
        }
        dump("douyin.room") {
            val m = Douyin.javaClass.getDeclaredMethod("roomInfo", String::class.java).apply { isAccessible = true }
            m.invoke(Douyin, douyinRoom)
        }
    }
}
