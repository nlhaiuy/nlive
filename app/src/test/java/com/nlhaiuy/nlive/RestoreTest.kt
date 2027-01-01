package com.nlhaiuy.nlive

import android.content.Context
import com.nlhaiuy.nlive.data.Backup
import com.nlhaiuy.nlive.data.Settings
import com.nlhaiuy.nlive.platform.Douyin
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RestoreTest {
    @Test
    fun roundTrip() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("live", Context.MODE_PRIVATE)
        prefs.edit().putString("follows", "bili:6").putInt("set_theme", 1).putBoolean("set_auto_full", true)
            .putString("set_platform_order", "huya,bili").putBoolean("dm_merge", false)
            .putFloat("dm_size", 20f).putString("bili_cookie", "secret").putString("dav_password", "x").apply()
        val text = Backup.export(context)
        assertEquals(text, Backup.export(context))
        assertFalse(text.contains("secret") || text.contains("dav_"))
        prefs.edit().clear().apply()
        val settings = Settings(context)
        assertEquals(0, settings.theme)
        Backup.restore(context, text)
        settings.reload()
        assertEquals(1, settings.theme)
        assertEquals(true, settings.autoFullscreen)
        assertEquals("huya,bili", settings.platformOrder)
        assertEquals(false, prefs.getBoolean("dm_merge", true))
        assertEquals(20f, prefs.getFloat("dm_size", 0f))
        println("RESTORE ok")
    }

    @Test
    fun douyinBusyRooms() = runBlocking {
        val rooms = Douyin.recommend(1)
        for (room in rooms.sortedByDescending { it.viewers.contains("万") }.take(6)) {
            var count = 0
            var notice = ""
            val started = System.currentTimeMillis()
            try {
                withTimeout(30_000) {
                    Douyin.danmaku(room.id).filter { if (it.user.isEmpty()) notice = it.text; it.user.isNotEmpty() }
                        .take(3).collect { count++ }
                }
            } catch (e: Throwable) {
                notice += " " + e.javaClass.simpleName
            }
            println("DY ${room.id} viewers=${room.viewers} count=$count ms=${System.currentTimeMillis() - started} $notice")
        }
    }
}
