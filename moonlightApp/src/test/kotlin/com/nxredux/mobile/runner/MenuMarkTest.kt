package com.nxredux.mobile.runner

import com.nxredux.mobile.settings.PadTheme
import com.nxredux.mobile.skin.SkinPackManifest
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The MENU button's mark is found in every skin, at one place: that is where the crescent covers NX Redux's. */
class MenuMarkTest {
    private val skins = File(System.getProperty("moonlight.assets")!!, "skins")

    @Test fun everySkinHasOneMenuMark() = PadTheme.entries.mapNotNull { it.skin }.forEach { id ->
        val pack = SkinPackManifest.parse(File(skins, "$id/skin.json").readText())!!
        assertNotNull(id, pack.menuMark("parts.webp"))
        val places = pack.layouts.filter { it.parts == "parts.webp" }.flatMap { it.controls }.filter { it.id == "MENU" && it.markSw > 0 }
            .map { MenuMark(it.markSx, it.markSy, it.markSw, it.markSh) }.toSet()
        assertEquals(id, 1, places.size)
    }
}
