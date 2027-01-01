package app.localmind.assistant.data.library

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ln

/** How well a passage answers a question's words, for the library's index and (3.0) the tablet's. */
object Bm25 {
    private const val K1 = 1.2
    private const val B = 0.75

    /**
     * BM25 for one row from matchinfo 'pcnalx' (32-bit native-order ints: phrases, columns,
     * rows, average length, this row's length, then per phrase: hits here, hits everywhere,
     * rows with a hit). Also returns how many of the query's words the row has.
     */
    fun score(matchinfo: ByteArray): Pair<Double, Int> {
        val ints = ByteBuffer.wrap(matchinfo).order(ByteOrder.nativeOrder()).asIntBuffer()
        val phrases = ints.get(0)
        val rows = ints.get(2).toDouble().coerceAtLeast(1.0)
        val avg = ints.get(3).toDouble().coerceAtLeast(1.0)
        val length = ints.get(4).toDouble()
        var score = 0.0
        var matched = 0
        for (i in 0 until phrases) {
            val hits = ints.get(5 + 3 * i).toDouble()
            if (hits <= 0) continue
            matched++
            val docs = ints.get(5 + 3 * i + 2).toDouble()
            val idf = ln((rows - docs + 0.5) / (docs + 0.5) + 1.0)
            score += idf * hits * (K1 + 1) / (hits + K1 * (1 - B + B * length / avg))
        }
        return score to matched
    }
}
