package app.localmind.assistant.domain.ink

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import kotlin.math.PI
import kotlin.math.roundToInt

/**
 * (2.21) A handwritten note as one file, read back with every size checked, since a file can
 * come from a backup. Pure Kotlin on purpose: no native parser sees these bytes.
 *
 * Layout: "SLNK" · version · the doc's details as JSON (length first, at most [MAX_META]) · then,
 * for each page, its strokes: tool, colour, width, which extras the points carry, the number of
 * points, then each point (x and y in tenths of a unit, the gap since the last point in ms, and
 * pressure, tilt and orientation as one byte each when carried). About 9 bytes a point.
 *
 * (2.72) Version 2 adds layers: each page's layers in the JSON (bottom first), and after each
 * stroke's width its layer (an index into its page's layers), its opacity (a byte) and its own
 * colour (ARGB, 0 for none). A note that uses none of that is still written as version 1, byte
 * for byte as before, so a device on an older SlothLlama can still read it; only a note with
 * layers needs 2.72 or newer.
 */
object InkCodec {
    private val MAGIC = byteArrayOf('S'.code.toByte(), 'L'.code.toByte(), 'N'.code.toByte(), 'K'.code.toByte())
    /** The newest version this app writes and reads. */
    const val VERSION = 2
    const val V1 = 1
    const val MAX_BYTES = 16 * 1024 * 1024
    const val MAX_META = 256 * 1024
    const val MAX_STROKES = 20_000
    const val MAX_POINTS = 10_000
    const val MAX_TOTAL_POINTS = 3_000_000
    /** Positions beyond these are clamped: room around the page, and inside a Short at tenths. */
    const val MIN_XY = -1000f
    const val MAX_XY = 3000f
    const val MAX_SIZE = 200f

    private const val HAS_PRESSURE = 1
    private const val HAS_TILT = 2
    private const val HAS_ORIENTATION = 4

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    @Serializable
    private data class Meta(
        val id: String,
        val paper: String = Paper.WHITE.name,
        val paperArgb: Int = 0,
        val createdAt: Long = 0,
        val updatedAt: Long = 0,
        val pages: List<PageMeta> = emptyList()
    )

    @Serializable
    private data class PageMeta(
        val id: String,
        val template: String = InkRules.BLANK,
        val trace: TraceSheet? = null,
        /** (v2) Bottom first; absent in version 1. */
        val layers: List<LayerMeta>? = null
    )

    @Serializable
    private data class LayerMeta(val id: String, val name: String = "", val visible: Boolean = true, val locked: Boolean = false, val opacity: Float = 1f)

    /** The version a file says it is (after the magic), or null if it isn't a notepad file. */
    fun versionOf(bytes: ByteArray): Int? =
        if (bytes.size > MAGIC.size && bytes.copyOf(MAGIC.size).contentEquals(MAGIC)) bytes[MAGIC.size].toInt() and 0xFF else null

    fun encode(doc: InkDoc): ByteArray {
        val v2 = InkRules.usesLayers(doc)
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.write(MAGIC)
            out.writeByte(if (v2) VERSION else V1)
            val meta = Meta(
                id = doc.id, paper = doc.paper.name, paperArgb = doc.paperArgb, createdAt = doc.createdAt, updatedAt = doc.updatedAt,
                pages = doc.pages.map { p ->
                    PageMeta(p.id, p.template, p.trace, if (v2) p.layers.take(InkRules.MAX_LAYERS).map { LayerMeta(it.id, it.name, it.visible, it.locked, it.opacity) } else null)
                }
            )
            val metaBytes = json.encodeToString(Meta.serializer(), meta).toByteArray(Charsets.UTF_8)
            out.writeInt(metaBytes.size)
            out.write(metaBytes)
            for (page in doc.pages) {
                val strokes = page.strokes.filter { it.tool.inks && it.points.isNotEmpty() }.take(MAX_STROKES)
                val layers = page.layers.take(InkRules.MAX_LAYERS)
                out.writeInt(strokes.size)
                for (s in strokes) writeStroke(out, s, if (v2) layers.indexOfFirst { it.id == s.layer }.coerceAtLeast(0) else -1)
            }
        }
        return bytes.toByteArray()
    }

    /** [layer]: the stroke's layer index for version 2, or -1 for version 1. */
    private fun writeStroke(out: DataOutputStream, s: InkStroke, layer: Int) {
        val points = s.points.take(MAX_POINTS)
        var flags = 0
        if (points.all { it.pressure >= 0f }) flags = flags or HAS_PRESSURE
        if (points.all { it.tilt >= 0f }) flags = flags or HAS_TILT
        if (points.all { it.orientation >= 0f }) flags = flags or HAS_ORIENTATION
        out.writeByte(s.tool.ordinal)
        out.writeByte(s.colour.ordinal)
        out.writeFloat(s.size.coerceIn(0.1f, MAX_SIZE))
        if (layer >= 0) {
            out.writeByte(layer)
            out.writeByte(((if (s.opacity.isFinite()) s.opacity else 1f).coerceIn(0f, 1f) * 255).roundToInt())
            out.writeInt(s.argb)
        }
        out.writeByte(flags)
        out.writeInt(points.size)
        var lastT = 0
        for (p in points) {
            out.writeShort(tenths(p.x))
            out.writeShort(tenths(p.y))
            val t = p.t.coerceAtLeast(lastT)
            out.writeShort((t - lastT).coerceAtMost(0xFFFF))
            lastT = t
            if (flags and HAS_PRESSURE != 0) out.writeByte(unit(p.pressure, 1.0))
            if (flags and HAS_TILT != 0) out.writeByte(unit(p.tilt, PI / 2))
            // Orientation is a turn, so 2π is 0 again: kept in 255ths, below a full turn.
            if (flags and HAS_ORIENTATION != 0) out.writeByte(((p.orientation / (2 * PI)).coerceIn(0.0, 1.0) * 255).roundToInt() % 255)
        }
    }

    private fun tenths(v: Float): Int = ((if (v.isFinite()) v else 0f).coerceIn(MIN_XY, MAX_XY) * 10f).roundToInt()

    private fun unit(v: Float, max: Double): Int = ((v / max).coerceIn(0.0, 1.0) * 254).roundToInt()

    /** The doc in [bytes], or null if they aren't a whole, sensible notepad file. */
    fun decode(bytes: ByteArray): InkDoc? {
        if (bytes.size < MAGIC.size + 5 || bytes.size > MAX_BYTES) return null
        return try {
            DataInputStream(ByteArrayInputStream(bytes)).use { read(it) }
        } catch (e: EOFException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        } catch (e: kotlinx.serialization.SerializationException) {
            null
        } catch (e: java.io.IOException) {
            null
        }
    }

    private fun read(input: DataInputStream): InkDoc? {
        val magic = ByteArray(MAGIC.size).also { input.readFully(it) }
        if (!magic.contentEquals(MAGIC)) return null
        val version = input.readUnsignedByte()
        if (version != V1 && version != VERSION) return null
        val metaSize = input.readInt()
        if (metaSize !in 2..MAX_META) return null
        val meta = json.decodeFromString(Meta.serializer(), String(ByteArray(metaSize).also { input.readFully(it) }, Charsets.UTF_8))
        val id = InkRules.validId(meta.id) ?: return null
        if (meta.pages.isEmpty() || meta.pages.size > InkRules.MAX_PAGES) return null
        val paper = Paper.entries.firstOrNull { it.name == meta.paper } ?: Paper.WHITE
        var total = 0
        val pages = meta.pages.map { pm ->
            val pageId = InkRules.validId(pm.id) ?: return null
            val layers = if (version == V1) listOf(InkRules.baseLayer()) else layersOf(pm.layers) ?: return null
            val count = input.readInt()
            if (count !in 0..MAX_STROKES) return null
            val strokes = ArrayList<InkStroke>(count)
            repeat(count) {
                val s = readStroke(input, if (version == V1) null else layers) ?: return null
                total += s.points.size
                if (total > MAX_TOTAL_POINTS) return null
                strokes += s
            }
            InkPage(pageId, strokes, pm.template.take(40), pm.trace?.let(TraceRules::clean), layers)
        }
        return InkDoc(id, pages, paper, meta.paperArgb, meta.createdAt, meta.updatedAt)
    }

    /** A page's layers from version 2: 1 to [InkRules.MAX_LAYERS], each id plain and once only. */
    private fun layersOf(list: List<LayerMeta>?): List<InkLayer>? {
        if (list.isNullOrEmpty() || list.size > InkRules.MAX_LAYERS) return null
        val ids = HashSet<String>()
        return list.map { m ->
            val id = InkRules.validId(m.id)?.takeIf(ids::add) ?: return null
            val name = m.name.filter { !it.isISOControl() }.trim().take(InkRules.MAX_LAYER_NAME).ifEmpty { "Layer" }
            InkLayer(id, name, m.visible, m.locked, if (m.opacity.isFinite()) m.opacity.coerceIn(0f, 1f) else 1f)
        }
    }

    /** [layers]: the page's, for version 2 (the stroke names one by index), or null for version 1. */
    private fun readStroke(input: DataInputStream, layers: List<InkLayer>?): InkStroke? {
        val tool = InkTool.entries.getOrNull(input.readUnsignedByte())?.takeIf { it.inks } ?: return null
        val colour = InkColour.entries.getOrNull(input.readUnsignedByte()) ?: return null
        val size = input.readFloat()
        if (!size.isFinite() || size <= 0f || size > MAX_SIZE) return null
        var layer = InkRules.BASE_LAYER
        var opacity = 1f
        var argb = 0
        if (layers != null) {
            layer = layers.getOrNull(input.readUnsignedByte())?.id ?: return null
            opacity = input.readUnsignedByte() / 255f
            argb = input.readInt()
        }
        val flags = input.readUnsignedByte()
        if (flags > 7) return null
        val n = input.readInt()
        if (n !in 1..MAX_POINTS) return null
        val points = ArrayList<InkPoint>(n)
        var t = 0
        repeat(n) {
            val x = input.readShort() / 10f
            val y = input.readShort() / 10f
            t += input.readUnsignedShort()
            val pressure = if (flags and HAS_PRESSURE != 0) input.readUnsignedByte().coerceAtMost(254) / 254f else InkRules.NONE
            val tilt = if (flags and HAS_TILT != 0) (input.readUnsignedByte().coerceAtMost(254) / 254.0 * PI / 2).toFloat() else InkRules.NONE
            val orientation = if (flags and HAS_ORIENTATION != 0) (input.readUnsignedByte().coerceAtMost(254) / 255.0 * 2 * PI).toFloat() else InkRules.NONE
            points += InkPoint(x.coerceIn(MIN_XY, MAX_XY), y.coerceIn(MIN_XY, MAX_XY), t, pressure, tilt, orientation)
        }
        return InkStroke(tool, colour, size, points, layer, opacity, argb)
    }
}
