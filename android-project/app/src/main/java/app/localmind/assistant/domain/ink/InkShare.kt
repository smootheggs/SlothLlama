package app.localmind.assistant.domain.ink

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.Locale

/**
 * (2.73) A handwritten note as one file to send to another device ("Name.slothnote"): by Quick
 * Share, Bluetooth, email or a folder, with no pairing and no Lobster. Read back with every size
 * checked, by the app's own Kotlin, since it can come from anyone.
 *
 * Layout: "SLNT" · version · the note's words and times as JSON (length first, at most
 * [MAX_META]) · the pages as an [InkCodec] file (length first).
 */
object InkShare {
    private val MAGIC = byteArrayOf('S'.code.toByte(), 'L'.code.toByte(), 'N'.code.toByte(), 'T'.code.toByte())
    const val VERSION = 1
    const val EXTENSION = "slothnote"
    /** What the share sheet is told: any app that takes files (Quick Share, Bluetooth, email, Drive). */
    const val MIME = "application/octet-stream"
    const val MAX_META = 64 * 1024
    const val MAX_TEXT = 20_000
    const val MAX_BYTES = InkCodec.MAX_BYTES + MAX_META + 16

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    @Serializable
    private data class Meta(val text: String = "", val createdAt: Long = 0, val updatedAt: Long = 0)

    /** A note that came in a file: its words (from outside, so marked so), its times, and its pages. */
    data class Shared(val text: String, val createdAt: Long, val updatedAt: Long, val doc: InkDoc)

    fun encode(text: String, doc: InkDoc): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { d ->
            d.write(MAGIC)
            d.writeByte(VERSION)
            val meta = json.encodeToString(Meta.serializer(), Meta(text.take(MAX_TEXT), doc.createdAt, doc.updatedAt)).toByteArray(Charsets.UTF_8)
            d.writeInt(meta.size)
            d.write(meta)
            val ink = InkCodec.encode(doc)
            d.writeInt(ink.size)
            d.write(ink)
        }
        return out.toByteArray()
    }

    /** The note in [bytes], or null if they aren't a whole, sensible note file. Its pages get [newId]. */
    fun decode(bytes: ByteArray, newId: String): Shared? {
        if (bytes.size < MAGIC.size + 9 || bytes.size > MAX_BYTES) return null
        val id = InkRules.validId(newId) ?: return null
        return runCatching {
            DataInputStream(ByteArrayInputStream(bytes)).use { input ->
                val magic = ByteArray(MAGIC.size).also { input.readFully(it) }
                if (!magic.contentEquals(MAGIC) || input.readUnsignedByte() != VERSION) return null
                val metaSize = input.readInt()
                if (metaSize !in 2..MAX_META) return null
                val meta = json.decodeFromString(Meta.serializer(), String(ByteArray(metaSize).also { input.readFully(it) }, Charsets.UTF_8))
                val inkSize = input.readInt()
                if (inkSize !in 1..InkCodec.MAX_BYTES || input.available() != inkSize) return null
                val ink = ByteArray(inkSize).also { input.readFully(it) }
                // The pages' own id is the sender's: it's checked as usual, then replaced, so a note
                // that comes in never takes the place of one here.
                val doc = InkCodec.decode(ink) ?: return null
                val text = meta.text.take(MAX_TEXT).filter { it == '\n' || it == '\t' || !it.isISOControl() }
                Shared(text, meta.createdAt.coerceAtLeast(0), meta.updatedAt.coerceAtLeast(0), doc.copy(id = id))
            }
        }.getOrNull()
    }

    /** A file name from the note's first line: "Shopping list.slothnote", or "Handwritten note.slothnote". */
    fun fileName(text: String): String {
        val first = text.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        val clean = first.filter { it.isLetterOrDigit() || it == ' ' || it == '-' || it == '_' }.trim().take(48)
        return (clean.ifEmpty { "Handwritten note" }) + ".$EXTENSION"
    }
}

/**
 * (2.73) A page as SVG, to open in a drawing app or a browser: the paper (unless [clear]), then
 * each shown layer as a group at its opacity, each stroke a round-capped line along its points
 * at its width. Lines come out evenly wide (pressure isn't carried).
 */
object InkSvg {
    fun page(doc: InkDoc, index: Int, clear: Boolean = false): String? {
        val page = doc.pages.getOrNull(index) ?: return null
        val paper = InkRules.paperArgb(doc)
        val dark = InkRules.isDark(paper)
        val sb = StringBuilder()
        val w = num(InkRules.PAGE_W)
        val h = num(InkRules.PAGE_H)
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"${w}\" height=\"${h}\" viewBox=\"0 0 $w $h\">\n")
        if (!clear) sb.append("<rect width=\"$w\" height=\"$h\" fill=\"${colour(paper)}\"/>\n")
        for ((layer, indices) in InkRules.layered(page)) {
            if (indices.isEmpty()) continue
            sb.append("<g opacity=\"${num(layer.opacity)}\" fill=\"none\" stroke-linecap=\"round\" stroke-linejoin=\"round\">\n")
            for (i in indices) {
                val s = page.strokes[i]
                if (s.points.isEmpty()) continue
                val argb = if (s.argb != 0) s.argb else InkRules.inkArgb(s.colour, dark)
                val toolAlpha = when (s.tool) {
                    InkTool.PENCIL -> 0xD0 / 255f
                    InkTool.HIGHLIGHTER -> 0x6A / 255f
                    else -> 1f
                }
                val alpha = toolAlpha * ((argb ushr 24) / 255f) * s.opacity.coerceIn(0f, 1f)
                val pts = if (s.points.size == 1) s.points + s.points else s.points
                sb.append("<polyline points=\"")
                pts.forEachIndexed { k, p -> if (k > 0) sb.append(' '); sb.append(num(p.x)).append(',').append(num(p.y)) }
                sb.append("\" stroke=\"${colour(argb)}\" stroke-width=\"${num(s.size)}\"")
                if (alpha < 1f) sb.append(" stroke-opacity=\"${num(alpha)}\"")
                sb.append("/>\n")
            }
            sb.append("</g>\n")
        }
        sb.append("</svg>\n")
        return sb.toString()
    }

    private fun colour(argb: Int) = "#%06X".format(argb and 0xFFFFFF)

    private fun num(v: Float): String {
        val f = if (v.isFinite()) v else 0f
        return String.format(Locale.US, "%.2f", f).trimEnd('0').trimEnd('.')
    }
}
