package dev.heems.labdeck.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class DestinationTest {
    @Test
    fun bottomNavigationMatchesTheSpec() {
        assertEquals(
            listOf("Dashboard", "Services", "Devices", "Tools", "Settings"),
            Destination.entries.map { it.name },
        )
    }
}
