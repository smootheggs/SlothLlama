package app.localmind.assistant.data.bubble

import android.content.Context
import app.localmind.assistant.domain.bubble.BubbleTab
import app.localmind.assistant.domain.bubble.BubbleTabRules
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * (2.20) Which tabs the bubbles show, and in what order: one line in app preferences
 * ("CHAT,NOTE,…"), carried in backups with the other settings. Nothing stored means the usual
 * tabs ([BubbleTabRules.DEFAULT]).
 */
@Singleton
class BubbleTabsStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private val _tabs = MutableStateFlow(BubbleTabRules.decode(prefs.getString(KEY, null)))
    val tabs: StateFlow<List<BubbleTab>> = _tabs.asStateFlow()

    fun set(tabs: List<BubbleTab>) {
        val clean = BubbleTabRules.clean(tabs)
        _tabs.value = clean
        prefs.edit().putString(KEY, BubbleTabRules.encode(clean)).apply()
    }

    /** Back to the usual tabs. */
    fun reset() {
        _tabs.value = BubbleTabRules.DEFAULT
        prefs.edit().remove(KEY).apply()
    }

    companion object {
        const val FILE = "bubble_tabs"
        private const val KEY = "tabs"
    }
}
