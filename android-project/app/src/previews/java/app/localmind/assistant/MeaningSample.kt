package app.localmind.assistant

import app.localmind.assistant.data.meaning.Meanings
import kotlin.math.sqrt

/** Words stood in for by what they're about, so "least" and "minimum" are near. */
internal class MeaningSample(override val readyId: String = "about-1") : Meanings {
    private val topics = listOf(setOf("minimum", "least", "lowest", "smallest"), setOf("cat", "kitten", "feline"), setOf("money", "salary", "pay"))
    private fun of(text: String): FloatArray {
        val w = text.lowercase().split(Regex("\\W+"))
        val v = FloatArray(topics.size + 1) { i -> if (i < topics.size) w.count { it in topics[i] }.toFloat() else 0.2f }
        val n = sqrt(v.sumOf { (it * it).toDouble() }).toFloat()
        return FloatArray(v.size) { v[it] / n }
    }
    override suspend fun embedQuery(text: String) = of(text)
    override suspend fun embedDocument(title: String, text: String) = of("$title $text")
}
