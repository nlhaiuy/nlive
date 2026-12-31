package com.nlhaiuy.nlive.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecoveryTest {
    @Test
    fun triesEveryLineOnce() {
        val recovery = Recovery()
        assertEquals(1, recovery.next(0, 3, false))
        assertEquals(2, recovery.next(1, 3, false))
        assertNull(recovery.next(2, 3, false))
    }

    @Test
    fun stableLineIsRetriedAndCountStartsOver() {
        val recovery = Recovery()
        assertEquals(1, recovery.next(0, 3, false))
        assertEquals(1, recovery.next(1, 3, true))
        assertEquals(2, recovery.next(1, 3, false))
        assertEquals(0, recovery.next(2, 3, false))
        assertNull(recovery.next(0, 3, false))
    }

    @Test
    fun singleLine() {
        assertNull(Recovery().next(0, 1, false))
        assertEquals(0, Recovery().next(0, 1, true))
    }
}
