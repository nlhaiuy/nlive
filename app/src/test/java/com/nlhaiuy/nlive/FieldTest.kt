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
        val douyu = JSONObject(fetch("https://www.douyu.com/japi/search/api/searchShow?kw=%E9%9F%B3%E4%B9%90&page=1&pageSize=20",
            mapOf("Referer" to "https://www.douyu.com/", "Cookie" to "dy_did=10000000000000000000000000001501; acf_did=10000000000000000000000000001501")))
        println("FIELD douyu.search ${douyu.toString().take(900)}")
        val huya = JSONObject(fetch("https://search.cdn.huya.com/?m=Search&do=getSearchContent&q=%E9%9F%B3%E4%B9%90&uid=0&v=1&typ=-5&livestate=0&rows=20&start=0"))
        println("FIELD huya.search ${huya.getJSONObject("response").getJSONObject("1").getJSONArray("docs").getJSONObject(0)}")
    }
}
