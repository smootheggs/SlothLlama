package app.localmind.assistant.data.persona

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * (2.34) Whether a persona thinks before it answers, when the model can: on, off, or (no entry)
 * as Settings → Thinking says. A maths tutor can think while a conversation partner answers
 * straight away. Kept apart from the persona, like [PersonaModelStore], so built-ins can have one.
 */
@Singleton
class PersonaThinkingStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("persona_thinking", Context.MODE_PRIVATE)

    private val _choices = MutableStateFlow(read())
    /** persona id → true (think first) or false (answer straight away); missing = as Settings. */
    val choices: StateFlow<Map<String, Boolean>> = _choices.asStateFlow()

    /** Whether [personaId] thinks, given Settings' choice for everyone else. */
    fun thinks(personaId: String, usual: Boolean): Boolean = _choices.value[personaId] ?: usual

    /** [thinks] null = as Settings. */
    fun set(personaId: String, thinks: Boolean?) {
        prefs.edit().apply {
            if (thinks == null) remove(personaId) else putBoolean(personaId, thinks)
        }.apply()
        _choices.value = read()
    }

    private fun read(): Map<String, Boolean> =
        prefs.all.mapNotNull { (key, value) -> (value as? Boolean)?.let { key to it } }.toMap()
}
