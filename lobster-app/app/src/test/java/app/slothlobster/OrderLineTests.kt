package app.slothlobster

import app.slothlobster.core.OrderLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderLineTests {
    @Test fun kindThenText() = assertEquals("Research · ECB rate decision", OrderLine.of("Research", "ECB rate decision\nmore"))
    @Test fun noDoubleKindWithColon() = assertEquals("Sports: nba", OrderLine.of("Sports", "Sports: nba"))
    @Test fun noDoubleKindWithSpace() = assertEquals("Markets for SlothDesk", OrderLine.of("Markets", "Markets for SlothDesk"))
    @Test fun caseAside() = assertEquals("sports: nba", OrderLine.of("Sports", "sports: nba"))
    @Test fun aWordThatOnlyStartsTheSame() = assertEquals("Watch · Watchmen reviews", OrderLine.of("Watch", "Watchmen reviews"))
    @Test fun emptyTextIsTheKind() = assertEquals("Fetch", OrderLine.of("Fetch", "  \n"))
    @Test fun otherJoint() = assertEquals("Research: gold", OrderLine.of("Research", "gold", joint = ": "))
    @Test fun capped() = assertEquals(90, OrderLine.of("X", "y".repeat(200)).length - "X · ".length)
    @Test fun wordAlone() {
        assertTrue(OrderLine.startsWithWord("Sports", "Sports"))
        assertFalse(OrderLine.startsWithWord("Sportsball", "Sports"))
        assertFalse(OrderLine.startsWithWord("Sports", ""))
    }
}
