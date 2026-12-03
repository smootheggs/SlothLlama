package app.localmind.assistant.ui.pinyin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.persona.ChineseStyleStore
import app.localmind.assistant.data.pinyin.PinyinExamples
import app.localmind.assistant.domain.persona.ChineseStyle
import app.localmind.assistant.domain.pinyin.PinyinTable
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** (1.77) The Pinyin table: the syllables are fixed; the example characters load once. */
@HiltViewModel
class PinyinTableViewModel @Inject constructor(
    private val examples: PinyinExamples,
    chineseStyleStore: ChineseStyleStore
) : ViewModel() {

    val hasDictionary: Boolean = examples.isAvailable

    private val _examples = MutableStateFlow<Map<String, PinyinTable.Example>?>(null)
    /** Each syllable and tone's character; null while they're being worked out. */
    val examplesByKey: StateFlow<Map<String, PinyinTable.Example>?> = _examples.asStateFlow()

    /** Simplified, traditional or both, as chosen in Settings → Chinese. */
    val style: StateFlow<ChineseStyle> = chineseStyleStore.style

    init {
        viewModelScope.launch {
            _examples.value = if (!hasDictionary) emptyMap() else try {
                examples.load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyMap()
            }
        }
    }
}
