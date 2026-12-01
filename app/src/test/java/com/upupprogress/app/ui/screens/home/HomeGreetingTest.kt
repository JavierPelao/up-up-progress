package com.upupprogress.app.ui.screens.home

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeGreetingTest {
    @Test fun greetingUsesTheExpectedHourBoundaries() {
        mapOf(
            0 to "Buenas noches", 5 to "Buenas noches",
            6 to "Buen día", 11 to "Buen día",
            12 to "Buenas tardes", 19 to "Buenas tardes",
            20 to "Buenas noches", 23 to "Buenas noches",
        ).forEach { (hour, greeting) ->
            assertEquals("$greeting, Javier", homeGreeting("Javier", hour))
        }
    }

    @Test fun greetingTrimsTheNameAndHandlesAMissingName() {
        assertEquals("Buen día, Franco", homeGreeting("  Franco  ", 8))
        assertEquals("Buenas tardes", homeGreeting(null, 14))
        assertEquals("Buenas noches", homeGreeting("   ", 22))
    }
}
