package app.localmind.assistant.ui.calc

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.calc.CalcStore
import app.localmind.assistant.domain.calc.Calc
import app.localmind.assistant.domain.calc.CalcEntry
import app.localmind.assistant.domain.calc.CalcLine
import app.localmind.assistant.domain.calc.CalcMode
import app.localmind.assistant.domain.calc.CalcSaved
import app.localmind.assistant.domain.math.MathEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * (1.56) The calculator: Simple and Scientific, with the history. Everything is worked out on the
 * tablet by the number engine; nothing is sent anywhere.
 */
@HiltViewModel
class CalcViewModel @Inject constructor(private val store: CalcStore) : ViewModel() {

    val saved: StateFlow<CalcSaved> = store.saved

    private val _entry = MutableStateFlow(CalcEntry())
    val entry: StateFlow<CalcEntry> = _entry.asStateFlow()

    /** Why the last = gave no answer, until the next key. */
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** inv: the trig keys become asin, acos, atan. */
    private val _inverse = MutableStateFlow(false)
    val inverse: StateFlow<Boolean> = _inverse.asStateFlow()

    /** The answer shown as a decimal rather than a fraction. */
    private val _asDecimal = MutableStateFlow(false)
    val asDecimal: StateFlow<Boolean> = _asDecimal.asStateFlow()

    val preview: StateFlow<MathEngine.Answer?> = combine(_entry, store.saved) { e, s ->
        Calc.preview(e, Calc.context(s, s.history.lastOrNull()?.value))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch { store.load() }
    }

    private val last: CalcLine? get() = saved.value.history.lastOrNull()

    fun press(key: String) {
        _error.value = null
        when (key) {
            "=" -> equals()
            "inv" -> _inverse.value = !_inverse.value
            else -> {
                val piece = FUNCTION_KEYS[key]?.let { if (_inverse.value) INVERSE[it] ?: it else it } ?: key
                if (key in FUNCTION_KEYS && _inverse.value) _inverse.value = false
                _entry.value = Calc.press(_entry.value, piece, last?.let(Calc::piece))
            }
        }
    }

    private fun equals() {
        val e = _entry.value
        if (e.isEmpty || e.fresh) return
        val s = saved.value
        Calc.equals(e, Calc.context(s, last?.value), System.currentTimeMillis())
            .onSuccess { line ->
                _asDecimal.value = false
                _entry.value = CalcEntry(fresh = true)
                viewModelScope.launch { store.update { Calc.remember(it, line) } }
            }
            .onFailure { _error.value = it.message ?: "That can't be worked out" }
    }

    /** A sum from the history: its answer joins what's being typed (exact where it was). */
    fun use(line: CalcLine) {
        _error.value = null
        // "ans" is the newest answer; an older line carries its own digits.
        val piece = Calc.piece(line).let { if (it == "ans" && line != last) Calc.digits(line) else it }
        val e = _entry.value
        _entry.value = CalcEntry((if (e.fresh) emptyList() else e.pieces) + piece)
    }

    fun setMode(mode: CalcMode) = viewModelScope.launch { store.update { it.copy(mode = mode) } }

    fun toggleDegrees() = viewModelScope.launch { store.update { it.copy(degrees = !it.degrees) } }

    fun toggleDecimal() { _asDecimal.value = !_asDecimal.value }

    fun clearHistory() = viewModelScope.launch { store.update { it.copy(history = emptyList()) } }

    /** A character from a keyboard; true when it was a calculator key. */
    fun typed(c: Char): Boolean {
        val key = Calc.keyFor(c) ?: return false
        press(key)
        return true
    }

    companion object {
        /** Scientific keys that put a function in, and what they put in. */
        val FUNCTION_KEYS = mapOf(
            "sin" to "sin(", "cos" to "cos(", "tan" to "tan(", "ln" to "ln(", "log" to "log(",
            "√" to "√(", "|x|" to "abs(", "x²" to "²", "n!" to "!", "×10ˣ" to "E"
        )
        val INVERSE = mapOf("sin(" to "asin(", "cos(" to "acos(", "tan(" to "atan(", "ln(" to "exp(", "log(" to "10^(")
    }
}
