package com.nlhaiuy.nlive.platform

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer

/** 虎牙使用的 Tars 编码，只实现弹幕需要的部分。 */
internal object Tars {
    private fun DataOutputStream.head(tag: Int, type: Int) = writeByte((tag shl 4) or type)

    fun build(block: DataOutputStream.() -> Unit): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).block()
        return bytes.toByteArray()
    }

    fun DataOutputStream.int(tag: Int, value: Int) {
        head(tag, 2)
        writeInt(value)
    }

    fun DataOutputStream.string(tag: Int, value: String) {
        val data = value.toByteArray()
        head(tag, 6)
        writeByte(data.size)
        write(data)
    }

    fun DataOutputStream.bytes(tag: Int, value: ByteArray) {
        head(tag, 13)
        head(0, 0)
        int(0, value.size)
        write(value)
    }

    fun DataOutputStream.short(tag: Int, value: Int) {
        head(tag, 1)
        writeShort(value)
    }

    fun DataOutputStream.long(tag: Int, value: Long) {
        head(tag, 3)
        writeLong(value)
    }

    fun DataOutputStream.struct(tag: Int, block: DataOutputStream.() -> Unit) {
        head(tag, 10)
        block()
        head(0, 11)
    }

    /** map<string, bytes> */
    fun DataOutputStream.map(tag: Int, values: Map<String, ByteArray>) {
        head(tag, 8)
        int(0, values.size)
        values.forEach { (key, value) ->
            string(0, key)
            bytes(1, value)
        }
    }

    fun DataOutputStream.emptyMap(tag: Int) = map(tag, kotlin.collections.emptyMap())

    fun DataOutputStream.strings(tag: Int, values: List<String>) {
        head(tag, 9)
        int(0, values.size)
        values.forEach { string(0, it) }
    }

    /** 解析为 tag -> 值；整数为 Long，结构体为 Map。 */
    fun read(data: ByteArray): Map<Int, Any> = readStruct(ByteBuffer.wrap(data))

    private fun readStruct(buf: ByteBuffer): Map<Int, Any> {
        val map = HashMap<Int, Any>()
        while (buf.hasRemaining()) {
            val (tag, type) = readHead(buf)
            if (type == 11) break
            map[tag] = readValue(buf, type)
        }
        return map
    }

    private fun readHead(buf: ByteBuffer): Pair<Int, Int> {
        val b = buf.get().toInt() and 0xff
        val tag = b shr 4
        return (if (tag == 15) buf.get().toInt() and 0xff else tag) to (b and 0x0f)
    }

    private fun readValue(buf: ByteBuffer, type: Int): Any = when (type) {
        0 -> buf.get().toLong()
        1 -> buf.short.toLong()
        2 -> buf.int.toLong()
        3 -> buf.long
        4 -> buf.float
        5 -> buf.double
        6 -> text(buf, buf.get().toInt() and 0xff)
        7 -> text(buf, buf.int)
        8 -> List(length(buf)) { readValue(buf, readHead(buf).second) to readValue(buf, readHead(buf).second) }
        9 -> List(length(buf)) { readValue(buf, readHead(buf).second) }
        10 -> readStruct(buf)
        12 -> 0L
        13 -> {
            readHead(buf)
            ByteArray(length(buf)).also { buf.get(it) }
        }
        else -> error("未知类型 $type")
    }

    private fun length(buf: ByteBuffer): Int {
        val n = (readValue(buf, readHead(buf).second) as Long).toInt()
        require(n in 0..buf.remaining())
        return n
    }

    private fun text(buf: ByteBuffer, size: Int): String {
        require(size in 0..buf.remaining())
        return String(ByteArray(size).also { buf.get(it) })
    }
}
