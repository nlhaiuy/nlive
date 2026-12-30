package com.nlhaiuy.nlive.platform

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

/** 只实现弹幕需要的 Protobuf 读写：整数和长度分隔字段。 */
internal class Proto(data: ByteArray) {
    private val fields = ArrayList<Pair<Int, Any>>()

    init {
        val buf = ByteBuffer.wrap(data)
        while (buf.hasRemaining()) {
            val tag = varint(buf).toInt()
            when (tag and 7) {
                0 -> fields.add((tag ushr 3) to varint(buf))
                1 -> buf.position(buf.position() + 8)
                2 -> {
                    val size = varint(buf).toInt()
                    require(size in 0..buf.remaining())
                    fields.add((tag ushr 3) to ByteArray(size).also { buf.get(it) })
                }
                5 -> buf.position(buf.position() + 4)
                else -> error("无法解析")
            }
        }
    }

    fun number(field: Int): Long = fields.firstOrNull { it.first == field }?.second as? Long ?: 0
    fun bytes(field: Int): ByteArray = fields.firstOrNull { it.first == field }?.second as? ByteArray ?: ByteArray(0)
    fun text(field: Int): String = String(bytes(field))
    fun all(field: Int): List<ByteArray> = fields.filter { it.first == field }.mapNotNull { it.second as? ByteArray }

    companion object {
        private fun varint(buf: ByteBuffer): Long {
            var result = 0L
            var shift = 0
            while (true) {
                val b = buf.get().toInt()
                result = result or ((b and 0x7f).toLong() shl shift)
                if (b and 0x80 == 0) return result
                shift += 7
                require(shift < 64)
            }
        }

        private fun ByteArrayOutputStream.varint(value: Long) {
            var v = value
            while (v and 0x7f.inv() != 0L) {
                write(((v and 0x7f) or 0x80).toInt())
                v = v ushr 7
            }
            write(v.toInt())
        }

        /** values 中的 Long 按整数写入，ByteArray 按长度分隔写入。 */
        fun build(vararg values: Pair<Int, Any>): ByteArray {
            val out = ByteArrayOutputStream()
            for ((field, value) in values) {
                if (value is Long) {
                    out.varint((field shl 3).toLong())
                    out.varint(value)
                } else {
                    val data = value as ByteArray
                    out.varint(((field shl 3) or 2).toLong())
                    out.varint(data.size.toLong())
                    out.write(data)
                }
            }
            return out.toByteArray()
        }
    }
}
