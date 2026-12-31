package com.nlhaiuy.nlive.player

/** 播放中断后决定接着试哪条线路。 */
internal class Recovery {
    private var failed = 0 // 连续没能稳定播放的线路数

    fun reset() {
        failed = 0
    }

    /** 返回下一条要试的线路，全部试过仍不行时返回 null。 */
    fun next(index: Int, size: Int, playedStably: Boolean): Int? {
        if (size <= 0) return null
        if (playedStably) {
            // 看得好好的突然断开，多半是网络抖动，先重连原线路
            failed = 0
            return index
        }
        failed++
        return if (failed >= size) null else (index + 1) % size
    }
}
