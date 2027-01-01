package app.localmind.assistant.data.meaning

import android.database.Cursor

/** Every passage's vector for one model, in memory for searching: passage [ids], what each is [of], and the numbers. */
class VectorTable(val model: String, private val ids: LongArray, private val of: LongArray, private val dims: Int, private val data: FloatArray) {

    /** The passages nearest [query], best first, among those [wanted] (by what they're of). */
    fun nearest(query: FloatArray, max: Int, wanted: (Long) -> Boolean): List<Pair<Long, Float>> {
        val scored = ArrayList<Pair<Long, Float>>()
        for (i in ids.indices) if (wanted(of[i])) scored += ids[i] to Vectors.similarity(query, data, i, dims)
        scored.sortByDescending { it.second }
        return scored.take(max)
    }

    companion object {
        /** From rows of (passage, what it's of, vector); null when there are none. */
        fun read(model: String, rows: Cursor): VectorTable? = rows.use { c ->
            val ids = ArrayList<Long>()
            val of = ArrayList<Long>()
            var dims = 0
            var data = FloatArray(0)
            while (c.moveToNext()) {
                val v = Vectors.fromBytes(c.getBlob(2))
                if (dims == 0) {
                    dims = v.size
                    data = FloatArray(dims * maxOf(c.count, 1))
                }
                if (v.size != dims || dims == 0) continue
                System.arraycopy(v, 0, data, ids.size * dims, dims)
                ids += c.getLong(0)
                of += c.getLong(1)
            }
            if (ids.isEmpty()) null else VectorTable(model, ids.toLongArray(), of.toLongArray(), dims, data)
        }
    }
}
