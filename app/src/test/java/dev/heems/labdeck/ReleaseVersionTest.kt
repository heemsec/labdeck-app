package dev.heems.labdeck

import org.junit.Assert.assertEquals
import org.junit.Test

class ReleaseVersionTest {
    @Test
    fun thePreparedReleaseUsesTheFormula() {
        assertEquals("1.0.0", BuildConfig.VERSION_NAME)
        assertEquals(1_000_099, BuildConfig.VERSION_CODE)
    }
}
