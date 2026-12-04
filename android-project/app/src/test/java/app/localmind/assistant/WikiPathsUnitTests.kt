package app.localmind.assistant

import app.localmind.assistant.domain.wiki.WikiPaths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.98: only a file truly inside SlothLlama's Wikipedia folder is opened by its path. */
class WikiPathsUnitTests {
    private val dir = "/storage/emulated/0/Android/media/app.localmind.assistant/Wikipedia"

    @Test
    fun `a file in the folder is inside it`() {
        assertTrue(WikiPaths.inside(dir, "$dir/wikipedia_en_all_mini_2026-09.zim"))
        assertTrue(WikiPaths.inside("$dir/", "$dir//es/./wikipedia_es_all_mini_2026-10.zim"))
    }

    @Test
    fun `the folder itself, a way out, and a lookalike are not`() {
        assertFalse(WikiPaths.inside(dir, dir))
        assertFalse(WikiPaths.inside(dir, "$dir/../../../../Download/wikipedia.zim"))
        assertFalse(WikiPaths.inside(dir, "${dir}2/wikipedia.zim"))
        assertFalse(WikiPaths.inside(dir, "/storage/emulated/0/Download/wikipedia.zim"))
        assertFalse(WikiPaths.inside("/", "/anything.zim"))
        assertEquals("/a/c", WikiPaths.clean("/a/b/../c/./"))
    }
}
