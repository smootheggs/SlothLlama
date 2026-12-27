package app.localmind.assistant

import app.localmind.assistant.domain.edition.Summaries
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** (2.86) A feed summary that's only the headline again isn't shown. */
class SummariesUnitTests {
    private val title = "OPEC holds output steady as prices slide"
    @Test fun `the same words`() = assertFalse(Summaries.worthShowing(title, "OPEC holds output steady as prices slide."))
    @Test fun `case and punctuation aside`() = assertFalse(Summaries.worthShowing(title, "opec holds output steady, as prices slide…"))
    @Test fun `the headline and the outlet`() = assertFalse(Summaries.worthShowing(title, "OPEC holds output steady as prices slide - Reuters"))
    @Test fun `empty`() = assertFalse(Summaries.worthShowing(title, "  "))
    @Test fun `a real summary`() = assertTrue(Summaries.worthShowing(title, "The group kept quotas unchanged for March, citing weak demand in Asia and rising US supply."))
    @Test fun `a summary that starts with the headline but goes on`() =
        assertTrue(Summaries.worthShowing(title, "OPEC holds output steady as prices slide. Ministers said the cut would last until the summer, and Saudi Arabia will keep its own extra cut."))
}
