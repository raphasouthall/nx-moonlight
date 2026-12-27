package com.nxredux.mobile

import com.nxredux.mobile.settings.PadTheme
import com.nxredux.mobile.ui.MOONLIGHT_LICENCES
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the app ships beside its code: the text of every licence the page lists, and every skin that can be chosen. */
class LicencesTest {
    private val assets = File(System.getProperty("moonlight.assets")!!)

    @Test fun everyListedLicenceHasItsTextAndNoTextIsUnlisted() {
        assertEquals(MOONLIGHT_LICENCES.map { it.file }.toSet(), File(assets, "licences").list()!!.toSet())
        MOONLIGHT_LICENCES.forEach { assertTrue(it.file, File(assets, "licences/${it.file}").readText().length > 300) }
    }

    @Test fun theAppsOwnTextIsTheWholeGpl() {
        val text = File(assets, "licences/app-gpl-3.0.txt").readText()
        assertTrue("source" in text.substringBefore("GNU GENERAL PUBLIC LICENSE\n"))
        assertTrue("END OF TERMS AND CONDITIONS" in text)
    }

    @Test fun everySkinIsThere() = PadTheme.entries.mapNotNull { it.skin }.forEach { assertTrue(it, File(assets, "skins/$it/skin.json").isFile) }
}
