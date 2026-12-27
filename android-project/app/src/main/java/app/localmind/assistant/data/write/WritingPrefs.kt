package app.localmind.assistant.data.write

import android.content.Context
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

    companion object {
        const val FILE = "writing"
        private const val PAGE = "page"
    }
}
