package com.nlhaiuy.nlive.platform

import java.security.MessageDigest
import java.util.Base64
import kotlin.random.Random

/**
 * 抖音弹幕连接用的 X-Bogus 签名。
 * 算法结构和常量参考了 SlotSun/dart_simple_live。
 */
internal object DouyinSign {
    private const val STANDARD = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private const val CUSTOM = "Dkdpgh4ZKsQB80/Mfvw36XI1R25+WUAlEi7NLboqYTOPuzmFjJnryx9HVGcaStCe"

    private fun digest(data: ByteArray) = MessageDigest.getInstance("MD5").digest(data)

    private fun rc4(key: Int, data: ByteArray): ByteArray {
        val box = IntArray(256) { it }
        fun swap(a: Int, b: Int) {
            box[a] = box[b].also { box[b] = box[a] }
        }
        var j = 0
        for (i in 0..255) {
            j = (j + box[i] + key) and 0xff
            swap(i, j)
        }
        var i = 0
        j = 0
        return ByteArray(data.size) { n ->
            i = (i + 1) and 0xff
            j = (j + box[i]) and 0xff
            swap(i, j)
            (data[n].toInt() xor box[(box[i] + box[j]) and 0xff]).toByte()
        }
    }

    /** params 是按固定顺序拼接的请求参数。 */
    fun sign(params: String, counter: Int = 1): String {
        val tail = digest(digest(params.toByteArray())).takeLast(2)
        val key = Random.nextInt(255)
        val payload = byteArrayOf(
            (counter and 0x3f).toByte(), 0, 1, 0x0e, 0x45, 0x3f, tail[0], tail[1], key.toByte(), 0
        )
        payload[9] = payload.take(9).fold(0) { sum, b -> sum xor b.toInt() }.toByte()
        val header = byteArrayOf((0x40 or Random.nextInt(32)).toByte(), key.toByte())
        return Base64.getEncoder().encodeToString(header + rc4(key, payload))
            .map { CUSTOM[STANDARD.indexOf(it)] }
            .joinToString("")
    }
}
