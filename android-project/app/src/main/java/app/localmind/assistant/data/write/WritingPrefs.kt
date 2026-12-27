package app.localmind.assistant.data.write

import android.content.Context
import app.localmind.assistant.domain.write.WriteFont
import app.localmind.assistant.domain.write.WriteLook
import app.localmind.assistant.domain.write.WriteSize
import app.localmind.assistant.domain.write.WriteSpacing
import app.localmind.assistant.domain.write.WriteWidth
import app.localmind.assistant.domain.write.WritingPage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * (2.77) How Writing looks on this device: the page's colour. App preferences (`writing`),
 * in backups with the other settings.
 */
@Singleton
class WritingPrefs @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private val _page = MutableStateFlow(WritingPage.of(prefs.getString(PAGE, null)))
    val page: StateFlow<WritingPage> = _page.asStateFlow()

    fun setPage(page: WritingPage) {
        prefs.edit().putString(PAGE, page.name).apply()
        _page.value = page
    }

    private inline fun <reified E : Enum<E>> enumOr(key: String, fallback: E): E =
        enumValues<E>().firstOrNull { it.name == prefs.getString(key, null) } ?: fallback

    /** (2.81) Where the bubble's jots go: a project's id, or null for Notes. */
    private val _jotTo = MutableStateFlow(prefs.getString(JOT_TO, null)?.let(app.localmind.assistant.domain.write.Binder::validId))
    val jotTo: StateFlow<String?> = _jotTo.asStateFlow()

    fun setJotTo(project: String?) {
        val id = project?.let(app.localmind.assistant.domain.write.Binder::validId)
        prefs.edit().putString(JOT_TO, id).apply()
        _jotTo.value = id
    }

    /** (2.81) Keep a copy in Notes of what's jotted into a project. Off unless you turn it on. */
    private val _keepCopy = MutableStateFlow(prefs.getBoolean(KEEP_COPY, false))
    val keepCopy: StateFlow<Boolean> = _keepCopy.asStateFlow()

    fun setKeepCopy(on: Boolean) {
        prefs.edit().putBoolean(KEEP_COPY, on).apply()
        _keepCopy.value = on
    }

    /** (2.80) The font, size, line spacing and column width. */
    private val _look = MutableStateFlow(
        WriteLook(WriteFont.of(prefs.getString(FONT, null)), enumOr(SIZE, WriteSize.M), enumOr(SPACING, WriteSpacing.EASY), enumOr(WIDTH, WriteWidth.BOOK))
    )
    val look: StateFlow<WriteLook> = _look.asStateFlow()

    fun setLook(look: WriteLook) {
        prefs.edit().putString(FONT, look.font.name).putString(SIZE, look.size.name).putString(SPACING, look.spacing.name).putString(WIDTH, look.width.name).apply()
        _look.value = look
    }

    companion object {
        const val FILE = "writing"
        private const val PAGE = "page"
        private const val JOT_TO = "jot_to"
        private const val KEEP_COPY = "keep_copy"
        private const val FONT = "font"
        private const val SIZE = "size"
        private const val SPACING = "spacing"
        private const val WIDTH = "width"
    }
}
