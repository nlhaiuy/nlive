package com.nlhaiuy.nlive

import com.nlhaiuy.nlive.update.Updater
import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateTest {
    @Test
    fun bothSourcesAgree() {
        val page = Updater.latestFromPage()
        val api = runCatching { Updater.latestFromApi() }
        println("UPDATE page=$page api=$api")
        api.getOrNull()?.let { assertEquals(page, it) }
    }
}
