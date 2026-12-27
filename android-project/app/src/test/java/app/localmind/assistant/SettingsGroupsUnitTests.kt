package app.localmind.assistant

import app.localmind.assistant.domain.settings.SettingsGroups
import app.localmind.assistant.domain.settings.SettingsGroups.Group
import app.localmind.assistant.domain.settings.SettingsGroups.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** (2.83) Settings' four groups and their search. */
class SettingsGroupsUnitTests {
    @Test fun `each section has its group`() {
        assertEquals(Group.LOOK, SettingsGroups.groupOf("Appearance"))
        assertEquals(Group.MODELS, SettingsGroups.groupOf("Model engine"))
        assertEquals(Group.PRIVATE, SettingsGroups.groupOf("Backup"))
        assertEquals(Group.LEARNING, SettingsGroups.groupOf("Voice"))
    }
    @Test fun `an unknown section still shows somewhere`() = assertEquals(Group.LOOK, SettingsGroups.groupOf("Something new"))
    @Test fun `search finds by what's inside`() {
        assertTrue(SettingsGroups.matches("Model engine", "vulkan"))
        assertTrue(SettingsGroups.matches("Chinese", "Jyutping"))
        assertFalse(SettingsGroups.matches("Backup", "vulkan"))
    }
    @Test fun `nothing open shows nothing but the groups`() = assertFalse(View().shows("Appearance"))
    @Test fun `a group shows its own`() {
        assertTrue(View(Group.PRIVATE).shows("Backup"))
        assertFalse(View(Group.PRIVATE).shows("Voice"))
    }
    @Test fun `a search crosses the groups`() {
        val v = View(Group.LOOK, "backup")
        assertTrue(v.shows("Backup"))
        assertFalse(v.shows("Appearance"))
    }
    @Test fun `all shows every section`() = assertTrue(View(all = true).shows("Voice"))
}
