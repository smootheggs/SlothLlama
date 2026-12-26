package app.localmind.assistant.ui.models

import androidx.lifecycle.ViewModel
import app.localmind.assistant.data.safety.SafetyCheck
import app.localmind.assistant.data.safety.SafetyState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** (2.57) The safety check's page: the check itself lives in [SafetyCheck], so it keeps going if you leave. */
@HiltViewModel
class SafetyCheckViewModel @Inject constructor(private val check: SafetyCheck) : ViewModel() {
    val state: StateFlow<SafetyState> = check.state
    fun start() = check.start()
    fun stop() = check.stop()
    fun clearMessage() = check.clearMessage()
    fun report(): String = check.report()
}
