package app.localmind.assistant.data.settings

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** How the assistant generates replies; chosen in Settings → Assistant. */
@Singleton
class AssistantSettingsStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("assistant", Context.MODE_PRIVATE)

    private val _thinking = MutableStateFlow(prefs.getBoolean(KEY_THINKING, false))

    /**
     * Reasoning models (Qwen3 / Qwen3.5, DeepSeek-R1 distills) think before answering when this is on.
     * Off by default: on a tablet, thinking adds a long silent pause to every reply.
     */
    val thinking: StateFlow<Boolean> = _thinking.asStateFlow()

    fun setThinking(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_THINKING, enabled).apply()
        _thinking.value = enabled
    }

    private val _reviewReminder = MutableStateFlow(prefs.getBoolean(KEY_REMINDER, false))
    /** A daily notification when flashcards are due. */
    val reviewReminder: StateFlow<Boolean> = _reviewReminder.asStateFlow()

    private val _reminderHour = MutableStateFlow(prefs.getInt(KEY_REMINDER_HOUR, 9))
    /** Hour of day (0–23) for the review reminder. */
    val reminderHour: StateFlow<Int> = _reminderHour.asStateFlow()

    fun setReviewReminder(enabled: Boolean, hour: Int = _reminderHour.value) {
        prefs.edit().putBoolean(KEY_REMINDER, enabled).putInt(KEY_REMINDER_HOUR, hour).apply()
        _reviewReminder.value = enabled
        _reminderHour.value = hour
    }

    private val _openToHome = MutableStateFlow(prefs.getBoolean(KEY_OPEN_TO_HOME, true))
    /** Open on the Home page (true) or straight into the last chat (false). */
    val openToHome: StateFlow<Boolean> = _openToHome.asStateFlow()

    fun setOpenToHome(home: Boolean) {
        prefs.edit().putBoolean(KEY_OPEN_TO_HOME, home).apply()
        _openToHome.value = home
    }

    private val _toolsOn = MutableStateFlow(prefs.getBoolean(KEY_TOOLS, true))
    /** Offline tools (calculator, units, clock, dates, timers, notes, calendar, dictionary). */
    val toolsOn: StateFlow<Boolean> = _toolsOn.asStateFlow()

    fun setToolsOn(on: Boolean) {
        prefs.edit().putBoolean(KEY_TOOLS, on).apply()
        _toolsOn.value = on
    }

    private val _toolsForTutors = MutableStateFlow(prefs.getBoolean(KEY_TOOLS_TUTORS, false))
    /** Tools in tutor chats too (off: a tutor's "what is 学习?" is a lesson, not a look-up). */
    val toolsForTutors: StateFlow<Boolean> = _toolsForTutors.asStateFlow()

    fun setToolsForTutors(on: Boolean) {
        prefs.edit().putBoolean(KEY_TOOLS_TUTORS, on).apply()
        _toolsForTutors.value = on
    }

    private val _replyTools = MutableStateFlow(prefs.getBoolean(KEY_REPLY_TOOLS, true))
    /** (1.65) The model may look things up while it answers; saves it offers wait for a tap. */
    val replyTools: StateFlow<Boolean> = _replyTools.asStateFlow()

    fun setReplyTools(on: Boolean) {
        prefs.edit().putBoolean(KEY_REPLY_TOOLS, on).apply()
        _replyTools.value = on
    }

    private val _personalStarters = MutableStateFlow(prefs.getBoolean(KEY_PERSONAL_STARTERS, true))
    /** (2.29) A new chat's Try asking may include ideas from your cards, calendar and notes. */
    val personalStarters: StateFlow<Boolean> = _personalStarters.asStateFlow()

    fun setPersonalStarters(on: Boolean) {
        prefs.edit().putBoolean(KEY_PERSONAL_STARTERS, on).apply()
        _personalStarters.value = on
    }

    private val _calendarOn = MutableStateFlow(prefs.getBoolean(KEY_CALENDAR, false))
    /** The assistant may read the tablet's calendar (Android's permission is asked as well). */
    val calendarOn: StateFlow<Boolean> = _calendarOn.asStateFlow()

    fun setCalendarOn(on: Boolean) {
        prefs.edit().putBoolean(KEY_CALENDAR, on).apply()
        _calendarOn.value = on
    }

    // --- Model engine (1.63) -------------------------------------------------------------------

    private val _contextTokens = MutableStateFlow(prefs.getInt(KEY_CONTEXT, DEFAULT_CONTEXT).let { if (it in CONTEXT_CHOICES) it else DEFAULT_CONTEXT })
    /** How much the model keeps in view, in tokens (capped at what the model was trained for). */
    val contextTokens: StateFlow<Int> = _contextTokens.asStateFlow()

    fun setContextTokens(tokens: Int) {
        val t = if (tokens in CONTEXT_CHOICES) tokens else DEFAULT_CONTEXT
        prefs.edit().putInt(KEY_CONTEXT, t).apply()
        _contextTokens.value = t
    }

    private val _cache8Bit = MutableStateFlow(prefs.getBoolean(KEY_CACHE_8BIT, false))
    /** An 8-bit cache: about half the memory for the same context, very slightly less exact. */
    val cache8Bit: StateFlow<Boolean> = _cache8Bit.asStateFlow()

    fun setCache8Bit(on: Boolean) {
        prefs.edit().putBoolean(KEY_CACHE_8BIT, on).apply()
        _cache8Bit.value = on
    }

    private val _modelTemplate = MutableStateFlow(prefs.getBoolean(KEY_MODEL_TEMPLATE, true))
    /** The model's own chat template (off: llama.cpp's built-in formats, as before 1.63). */
    val modelTemplate: StateFlow<Boolean> = _modelTemplate.asStateFlow()

    fun setModelTemplate(on: Boolean) {
        prefs.edit().putBoolean(KEY_MODEL_TEMPLATE, on).apply()
        _modelTemplate.value = on
    }

    private val _savedStarts = MutableStateFlow(prefs.getBoolean(KEY_SAVED_STARTS, true))
    /** A persona's long prompt is kept on the tablet once read, so the next chat starts sooner. */
    val savedStarts: StateFlow<Boolean> = _savedStarts.asStateFlow()

    fun setSavedStarts(on: Boolean) {
        prefs.edit().putBoolean(KEY_SAVED_STARTS, on).apply()
        _savedStarts.value = on
    }

    private val _shapeCards = MutableStateFlow(prefs.getBoolean(KEY_SHAPE_CARDS, true))
    /** Idea, rule and gist cards are held to their lines once one starts. */
    val shapeCards: StateFlow<Boolean> = _shapeCards.asStateFlow()

    fun setShapeCards(on: Boolean) {
        prefs.edit().putBoolean(KEY_SHAPE_CARDS, on).apply()
        _shapeCards.value = on
    }

    companion object {
        /** Context sizes offered in Settings; 6144 was the only size before 1.63. */
        val CONTEXT_CHOICES = listOf(4096, 6144, 8192, 12288, 16384)
        const val DEFAULT_CONTEXT = 6144
        private const val KEY_CONTEXT = "context_tokens"
        private const val KEY_CACHE_8BIT = "cache_8bit"
        private const val KEY_MODEL_TEMPLATE = "model_template"
        private const val KEY_SAVED_STARTS = "saved_starts"
        private const val KEY_SHAPE_CARDS = "shape_cards"
        private const val KEY_REPLY_TOOLS = "reply_tools"
        private const val KEY_PERSONAL_STARTERS = "personal_starters"
        private const val KEY_TOOLS = "tools_on"
        private const val KEY_TOOLS_TUTORS = "tools_for_tutors"
        private const val KEY_CALENDAR = "calendar_on"
        private const val KEY_OPEN_TO_HOME = "open_to_home"
        private const val KEY_THINKING = "thinking"
        private const val KEY_REMINDER = "review_reminder"
        private const val KEY_REMINDER_HOUR = "review_reminder_hour"
    }
}
