package app.localmind.assistant.data.meaning

import android.database.Cursor

/** (3.0.8) The vectors of some things' passages, by the thing they're of: for how alike two of them are. */
class SourceVectors(val model: String, private val of: List<String>, private val dims: Int, private val data: FloatArray) {

    /** Each thing's likeness to [query]: that of its closest passage. */
    fun likeness(query: FloatArray, except: String? = null): List<Pair<String, Float>> {
        val best = LinkedHashMap<String, Float>()
        for (i in of.indices) if (of[i] != except) {
            val s = Vectors.similarity(query, data, i, dims)
            if (s > (best[of[i]] ?: -1f)) best[of[i]] = s
        }
        return best.toList()
    }

    /** What [ref] is about as a whole: the middle of its passages, unit length. Null when it has none yet. */
    fun middle(ref: String): FloatArray? {
        val sum = FloatArray(dims)
        var any = false
        for (i in of.indices) if (of[i] == ref) { any = true; for (d in 0 until dims) sum[d] += data[i * dims + d] }
        if (!any) return null
        val length = kotlin.math.sqrt(sum.sumOf { (it * it).toDouble() }).toFloat()
        return if (length == 0f) null else FloatArray(dims) { sum[it] / length }
    }

    companion object {
        /** From rows of (thing, vector); null when there are none. */
        fun read(model: String, rows: Cursor): SourceVectors? = rows.use { c ->
            val of = ArrayList<String>()
            var dims = 0
            var data = FloatArray(0)
            while (c.moveToNext()) {
                val v = Vectors.fromBytes(c.getBlob(1))
                if (dims == 0) { dims = v.size; data = FloatArray(dims * maxOf(c.count, 1)) }
                if (v.size != dims || dims == 0) continue
                System.arraycopy(v, 0, data, of.size * dims, dims)
                of += c.getString(0)
            }
            if (of.isEmpty()) null else SourceVectors(model, of, dims, data)
        }
    }
}
