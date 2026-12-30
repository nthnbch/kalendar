package ch.nthnbch.kalendar.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LatestReleaseTest {

    @Test
    fun readsTheVersionFromTheRedirect() {
        assertEquals("1.6.5", Updater.versionIn("https://github.com/nthnbch/kalendium/releases/tag/v1.6.5"))
    }

    @Test
    fun refusesAnythingElse() {
        // Without any release, GitHub redirects to the list.
        assertNull(Updater.versionIn("https://github.com/nthnbch/kalendium/releases"))
        assertNull(Updater.versionIn("https://github.com/nthnbch/kalendium/releases/tag/../../evil"))
        assertNull(Updater.versionIn(null))
    }
}
