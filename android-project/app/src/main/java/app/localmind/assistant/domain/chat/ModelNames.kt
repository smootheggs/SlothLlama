package app.localmind.assistant.domain.chat

/**
 * (2.87) A model's name short enough for a phone's top bar: its family, version and size
 * ("Qwen2.5-3B-Instruct" → "Qwen2.5 3B", "gemma-4-E4B-it" → "gemma 4 E4B"). A name without a size
 * keeps its first three words, less the ones every model has ("Instruct", "it").
 */
fun shortModelName(name: String): String {
    val words = name.split('-', '_', ' ').filter { it.isNotBlank() }
    if (words.size < 2) return name
    // The family, and the version when it's a word of its own.
    val family = listOf(words[0]) + words.drop(1).takeWhile { VERSION.matches(it) }
    val size = words.drop(1).firstOrNull { SIZE.matches(it) }
    val kept = if (size != null) family + size
    else words.filterIndexed { i, w -> i == 0 || w.lowercase() !in EVERYDAY }.take(3)
    return kept.joinToString(" ")
}

private val VERSION = Regex("v?\\d+(\\.\\d+)*")
private val SIZE = Regex("[A-Za-z]?\\d+(\\.\\d+)?[BbMm]")
private val EVERYDAY = setOf("instruct", "it", "chat", "base", "gguf")
