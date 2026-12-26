package app.localmind.assistant

import app.localmind.assistant.domain.calc.Calc
import org.junit.Assert.assertEquals
import org.junit.Test

/** 2.44.2: the keypad's keys fit the room they're given. */
class CalcKeypadUnitTests {
    @Test
    fun `keys fit the room, within their limits`() {
        assertEquals(58f, Calc.keyHeight(80f, 58f, 36f), 0f)   // room to spare: the usual size
        assertEquals(47f, Calc.keyHeight(47f, 58f, 36f), 0f)   // less room: shorter keys, all rows shown
        assertEquals(36f, Calc.keyHeight(20f, 58f, 36f), 0f)   // very little: the shortest, and it scrolls
    }
}
