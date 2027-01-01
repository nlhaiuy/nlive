package com.nlhaiuy.nlive

import com.nlhaiuy.nlive.platform.fetch
import com.nlhaiuy.nlive.platform.encode
import org.json.JSONObject
import org.junit.Test

class RawTest {
    @Test
    fun raw() {
        val headers = mapOf("Referer" to "https://www.douyu.com/", "Cookie" to "dy_did=10000000000000000000000000001501; acf_did=10000000000000000000000000001501")
        for (word in listOf("王者荣耀", "英雄联盟", "户外")) for (page in 1..3) for (size in listOf(20, 50)) {
            try {
                val data = JSONObject(fetch("https://www.douyu.com/japi/search/api/searchShow?kw=${encode(word)}&page=$page&pageSize=$size", headers)).getJSONObject("data")
                println("RAW $word p$page s$size " + data.keys().asSequence().joinToString { k ->
                    val v = data.get(k); if (v is org.json.JSONArray) "$k[${v.length()}]" else "$k=${v.toString().take(40)}" })
            } catch (e: Exception) { println("RAW $word p$page $e") }
        }
        for (url in listOf("https://www.douyu.com/betard/999999999999", "https://www.douyu.com/betard/2")) try {
            println("RAW betard " + fetch(url, headers).take(120).replace('\n', ' '))
        } catch (e: Exception) { println("RAW betard $e") }
        for (id in listOf("1", "5", "54", "600", "1008", "1223")) for (i in 1..2) try {
            println("RAW cate $id " + fetch("https://www.douyu.com/gapi/rkc/directory/mixList/2_$id/1", headers).length)
        } catch (e: Exception) { println("RAW cate $id $e") }
    }
}
