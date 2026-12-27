package app.localmind.assistant.ui.trading

import app.localmind.assistant.ui.common.slidingRow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.localmind.assistant.domain.trading.OptionsMath
import app.localmind.assistant.domain.trading.Structures
import app.localmind.assistant.ui.econ.Plot
import app.localmind.assistant.ui.econ.Shape
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P
import java.util.Locale
import kotlin.math.abs

/**
 * (2.66) SlothDesk › Calculators › Structures: two to four European legs on one underlying
 * ([Structures], Garman–Kohlhagen per leg), their cost and net Greeks, a P&L grid across spot and
 * vol moves at a chosen day, and the payoff at the first expiry with its breakevens. Every number
 * is worked out here; Ask sends the sheet, grid included, to the Trader as it is.
 *
 * Inputs live in [CalcInputs] like the other calculators': the market (`st.spot`, `st.rate`,
 * `st.q`), the presets' days, vol and size, and each leg as one value `st.leg0`…`st.leg3`
 * ("C|10|2744.9|30|16": call or put, size (sold < 0), strike, days, vol %).
 */
@Composable
internal fun StructuresCalc(inputs: CalcInputs, facts: DeskFacts?): Sheet? {
    About("Two to four options on one underlying, priced together: a preset to start from, or your own legs. The grid shows the P&L if spot and vol move, by the day you choose; the curve shows the payoff at the first expiry.")
    TwoFields(
        { Field("Spot", inputs.get("st.spot"), "", number = true) { inputs.set("st.spot", it) } },
        { BorrowedField("Rate %", inputs, "st.rate", rateFrom(facts?.usdRate), facts?.usdRate?.let { "3-month T-bill on ${it.date}, from SlothDesk" }) }
    )
    Field("Lease / foreign / yield %", inputs.get("st.q", "0"), "", number = true) { inputs.set("st.q", it) }
    val market = market(inputs, facts)

    SubLabel("Start from")
    Row(Modifier.padding(top = 4.dp).slidingRow(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Structures.Preset.entries.forEach { p ->
            Pill(p.label, selected = inputs.get("st.preset") == p.name, quiet = true, small = true) {
                if (market == null) return@Pill
                val days = inputs.get("st.days", "30").num()?.takeIf { it > 0 } ?: return@Pill
                val vol = inputs.get("st.vol", "16").num()?.takeIf { it > 0 }?.div(100) ?: return@Pill
                val size = inputs.get("st.size", "1").num()?.takeIf { it > 0 } ?: return@Pill
                val legs = Structures.preset(p, market, days, vol, size)
                legs.forEachIndexed { i, l -> inputs.set("st.leg$i", encode(l)) }
                for (i in legs.size until MAX_LEGS) inputs.set("st.leg$i", "")
                inputs.set("st.preset", p.name)
                inputs.set("st.edit", "")
            }
        }
    }
    if (market == null) Hint("Fill in spot and the rates first; a preset sets its strikes from them.")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) { Field("Days", inputs.get("st.days", "30"), "", number = true) { inputs.set("st.days", it) } }
        Column(Modifier.weight(1f)) { Field("Vol %", inputs.get("st.vol", "16"), "", number = true) { inputs.set("st.vol", it) } }
        Column(Modifier.weight(1f)) { Field("Size", inputs.get("st.size", "1"), "", number = true) { inputs.set("st.size", it) } }
    }
    Hint("Presets: 25-delta wings for the risk reversal, strangle and collar; at the forward for the straddle, spreads (to a 25-delta strike) and calendar (the far leg three times as long).")

    SubLabel("Legs")
    val legs = (0 until MAX_LEGS).mapNotNull { i -> decode(inputs.get("st.leg$i"))?.let { i to it } }
    val editing = inputs.get("st.edit").toIntOrNull()
    legs.forEach { (i, leg) ->
        LegRow(leg, open = editing == i) { inputs.set("st.edit", if (editing == i) "" else i.toString()) }
        if (editing == i) LegEditor(inputs, i, leg)
    }
    if (legs.isEmpty()) Hint("No legs yet: pick a preset, or add one.")
    if (legs.size < MAX_LEGS) {
        Row(Modifier.padding(top = 4.dp)) {
            QuietButton("+ Add a leg") {
                val free = (0 until MAX_LEGS).first { i -> decode(inputs.get("st.leg$i")) == null }
                val spot = market?.spot ?: inputs.get("st.spot").num() ?: 100.0
                val base = legs.lastOrNull()?.second ?: Structures.Leg(OptionsMath.Kind.CALL, 1.0, spot, 30.0, 0.16)
                inputs.set("st.leg$free", encode(base.copy(strike = spot)))
                inputs.set("st.preset", "")
                inputs.set("st.edit", free.toString())
            }
        }
    }

    if (market == null || legs.isEmpty()) return null
    val list = legs.map { it.second }
    val t = Structures.totals(list, market)
    val first = list.minOf { it.days }
    val spots = (0..240).map { market.spot * (0.7 + it * 0.0025) }
    val breakevens = Structures.breakevens(list, market, spots)
    val on = inputs.get("st.on", "7")
    val daysOn = when (on) { "0" -> 0.0; "30" -> 30.0; "exp" -> first; else -> 7.0 }
    val skewKey = inputs.get("st.skew", "0").takeIf { it in SKEWS } ?: "0"
    val skew = skewKey.toDouble() / 100
    val grid = Structures.grid(list, market, SPOT_MOVES, VOL_MOVES, daysOn, skew)

    val inputsOut = mutableListOf(
        "Spot" to plain(market.spot), "Rate (continuous)" to pct(market.r), "Second rate (continuous)" to pct(market.q)
    )
    list.forEachIndexed { i, l -> inputsOut += "Leg ${i + 1}" to legText(l) }
    val results = listOf(
        (if (t.value < 0) "Net credit" else "Net debit") to plain(abs(t.value), 2),
        "Delta" to signed(t.delta), "Gamma" to plain(t.gamma, 4),
        "Vega (per vol point)" to signed(t.vega), "Theta (per day)" to signed(t.theta),
        "Breakeven at first expiry" to (breakevens.joinToString(", ") { plain(it, 1) }.ifEmpty { "none from −30% to +30%" })
    )
    val gridNote = buildString {
        appendLine("P&L ${onLabel(on, first)} against today's value (rows: vol move in points; columns: spot move)" +
            (if (skew != 0.0) ", with the smile tilted ${skewLabel(skewKey)} vol points per 10% above the forward (the same down below it):" else ":"))
        appendLine("vol \\ spot  " + SPOT_MOVES.joinToString("  ") { pctMove(it) })
        grid.forEachIndexed { r, row -> appendLine(volMove(VOL_MOVES[r]) + "  " + row.joinToString("  ") { whole(it.pnl) }) }
    }.trimEnd()
    return Sheet(
        "Option structure", inputsOut, results,
        note = "European legs, Garman–Kohlhagen; days / 365, rates continuous. An expired leg is worth what it pays.\n$gridNote",
        extra = { wide -> StressAndPayoff(inputs, on, skewKey, first, grid, list, market, spots, breakevens, wide) }
    )
}

private const val MAX_LEGS = 4
private val SPOT_MOVES = listOf(-0.10, -0.05, -0.02, 0.0, 0.02, 0.05, 0.10)
private val VOL_MOVES = listOf(0.05, 0.02, 0.0, -0.02, -0.05)
/** (2.68) Skew tilts, vol points per 10% of log-moneyness from the forward. */
private val SKEWS = listOf("-2", "-1", "0", "1", "2")
private fun skewLabel(k: String) = if (k == "0") "0" else (if (k.startsWith("-")) "−" + k.drop(1) else "+$k")
/** On a phone the grid keeps the middle five spot moves. */
private val PHONE_COLUMNS = 1..5

private fun market(inputs: CalcInputs, facts: DeskFacts?): Structures.Market? {
    val s = inputs.get("st.spot").num()?.takeIf { it > 0 } ?: return null
    val r = (if (inputs.has("st.rate")) inputs.get("st.rate") else rateFrom(facts?.usdRate).orEmpty()).rate() ?: return null
    val q = inputs.get("st.q", "0").rate() ?: return null
    return Structures.Market(s, r, q)
}

/** "C|10|2744.9|30|16": kind, size, strike, days, vol %. */
private fun encode(l: Structures.Leg): String = listOf(
    if (l.kind == OptionsMath.Kind.CALL) "C" else "P",
    plainNumber(l.qty), plainNumber(l.strike), plainNumber(l.days), plainNumber(l.vol * 100)
).joinToString("|")

private fun decode(s: String): Structures.Leg? {
    val p = s.split('|')
    if (p.size != 5) return null
    val kind = when (p[0]) { "C" -> OptionsMath.Kind.CALL; "P" -> OptionsMath.Kind.PUT; else -> return null }
    val qty = p[1].toDoubleOrNull()?.takeIf { it.isFinite() && it != 0.0 && abs(it) <= 1e9 } ?: return null
    val strike = p[2].toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 } ?: return null
    val days = p[3].toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 && it <= 3650 } ?: return null
    val vol = p[4].toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 && it <= 500 }?.div(100) ?: return null
    return Structures.Leg(kind, qty, strike, days, vol)
}

private fun plainNumber(v: Double): String = if (v == Math.rint(v) && abs(v) < 1e12) v.toLong().toString() else "%.4f".format(Locale.US, v).trimEnd('0').trimEnd('.')

private fun legText(l: Structures.Leg): String =
    "${if (l.qty > 0) "Buy" else "Sell"} ${plainNumber(abs(l.qty))} · ${if (l.kind == OptionsMath.Kind.CALL) "call" else "put"} ${plain(l.strike, 1)} · ${plainNumber(l.days)}d · ${plainNumber(l.vol * 100)}%"

private fun whole(v: Double) = "%+,.0f".format(Locale.US, v).let { if (it == "+0" || it == "-0") "0" else it }.replace('-', '−')
private fun pctMove(v: Double) = if (v == 0.0) "0" else "%+.0f%%".format(Locale.US, v * 100).replace('-', '−')
private fun volMove(v: Double) = if (v == 0.0) "0" else "%+.0f".format(Locale.US, v * 100).replace('-', '−')

private fun onLabel(on: String, first: Double) = when (on) {
    "0" -> "today"
    "30" -> "30 days on"
    "exp" -> "at the first expiry (${plainNumber(first)} days)"
    else -> "a week on"
}

@Composable
private fun SubLabel(text: String) {
    Text(text, color = P.Muted, style = SlothType.Section, modifier = Modifier.padding(top = 18.dp).semantics { heading() })
}

@Composable
private fun Hint(text: String) {
    Text(text, color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun LegRow(leg: Structures.Leg, open: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.padding(top = 6.dp).fillMaxWidth().heightIn(min = 48.dp).clip(SlothShapes.Row).background(P.Card)
            .clickable(role = Role.Button, onClickLabel = if (open) "Close this leg" else "Change this leg", onClick = onClick)
            .semantics { stateDescription = if (open) "open" else "closed" }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(legText(leg), color = P.Text, style = SlothType.Body, modifier = Modifier.weight(1f))
        Text(if (open) "Done" else "Change", color = P.Accent, style = SlothType.Small)
    }
}

@Composable
private fun LegEditor(inputs: CalcInputs, i: Int, leg: Structures.Leg) {
    fun put(l: Structures.Leg) { inputs.set("st.leg$i", encode(l)); inputs.set("st.preset", "") }
    Column(Modifier.padding(start = 8.dp, top = 4.dp, bottom = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill("Buy", selected = leg.qty > 0, quiet = true, small = true) { put(leg.copy(qty = abs(leg.qty))) }
            Pill("Sell", selected = leg.qty < 0, quiet = true, small = true) { put(leg.copy(qty = -abs(leg.qty))) }
            Pill("Call", selected = leg.kind == OptionsMath.Kind.CALL, quiet = true, small = true) { put(leg.copy(kind = OptionsMath.Kind.CALL)) }
            Pill("Put", selected = leg.kind == OptionsMath.Kind.PUT, quiet = true, small = true) { put(leg.copy(kind = OptionsMath.Kind.PUT)) }
        }
        // Each field writes only a valid number back; the leg keeps its last good value meanwhile.
        TwoFields(
            { NumberField("st.leg$i.Size", "Size", plainNumber(abs(leg.qty))) { v -> if (v > 0) put(leg.copy(qty = if (leg.qty < 0) -v else v)) } },
            { NumberField("st.leg$i.Strike", "Strike", plainNumber(leg.strike)) { v -> if (v > 0) put(leg.copy(strike = v)) } }
        )
        TwoFields(
            { NumberField("st.leg$i.Days", "Days", plainNumber(leg.days)) { v -> if (v > 0 && v <= 3650) put(leg.copy(days = v)) } },
            { NumberField("st.leg$i.Vol %", "Vol %", plainNumber(leg.vol * 100)) { v -> if (v > 0 && v <= 500) put(leg.copy(vol = v / 100)) } }
        )
        Row(Modifier.padding(top = 4.dp)) {
            QuietButton("Remove this leg", muted = true) {
                inputs.set("st.leg$i", "")
                inputs.set("st.preset", "")
                inputs.set("st.edit", "")
            }
        }
    }
}

/**
 * A number field over a leg's value. What you type stays as typed ("2744." on the way to
 * "2744.5", or empty while you retype); a number that parses updates the leg. A change from
 * elsewhere (a preset) replaces the text unless it already says the same number.
 */
@Composable
private fun NumberField(key: String, label: String, value: String, onNumber: (Double) -> Unit) {
    var text by rememberSaveable(key) { mutableStateOf(value) }
    var seen by rememberSaveable(key) { mutableStateOf(value) }
    if (value != seen) {
        seen = value
        if (text.num() != value.num()) text = value
    }
    Field(label, text, "", number = true) { typed ->
        text = typed
        typed.num()?.takeIf { it.isFinite() }?.let(onNumber)
    }
}

@Composable
private fun StressAndPayoff(
    inputs: CalcInputs, on: String, skew: String, first: Double, grid: List<List<Structures.Cell>>,
    legs: List<Structures.Leg>, m: Structures.Market, spots: List<Double>, breakevens: List<Double>, wide: Boolean
) {
    SubLabel("P&L ${onLabel(on, first)}")
    Text("Spot moves across, vol points down; against today's value.", color = P.Faint, style = SlothType.Small)
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("0" to "Today", "7" to "+7d", "30" to "+30d", "exp" to "Expiry").forEach { (k, label) ->
            Pill(label, selected = on == k, quiet = true, small = true) { inputs.set("st.on", k) }
        }
    }
    // (2.68) A skew move with the vol move: negative lifts the low strikes (puts in gold, say), positive the high ones.
    Text("Skew tilt: vol points per 10% from the forward, up above it and down below (negative the other way).", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 8.dp))
    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SKEWS.forEach { k -> Pill(skewLabel(k), selected = skew == k, quiet = true, small = true) { inputs.set("st.skew", k) } }
    }
    val columns = if (wide) SPOT_MOVES.indices else PHONE_COLUMNS
    Column(Modifier.padding(top = 10.dp).fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.width(36.dp))
            columns.forEach { c ->
                Text(pctMove(SPOT_MOVES[c]), color = P.Faint, style = SlothType.Data, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            }
        }
        grid.forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(volMove(VOL_MOVES[r]), color = P.Faint, style = SlothType.Data, modifier = Modifier.width(36.dp))
                columns.forEach { c ->
                    val cell = row[c]
                    val centre = cell.spotMove == 0.0 && cell.volMove == 0.0
                    val tint = when {
                        cell.pnl >= 0.5 -> P.Success
                        cell.pnl <= -0.5 -> P.Danger
                        else -> P.Text
                    }
                    // The sign carries the meaning; the colour only repeats it.
                    Text(
                        whole(cell.pnl), color = tint, style = SlothType.Data, textAlign = TextAlign.End, maxLines = 1,
                        modifier = Modifier.weight(1f)
                            .then(if (centre) Modifier.clip(SlothShapes.Tag).background(P.Elevated) else Modifier)
                            .semantics { contentDescription = "Spot ${pctMove(cell.spotMove)}, vol ${volMove(cell.volMove)} points: ${whole(cell.pnl)}" }
                    )
                }
            }
        }
    }
    if (!wide) Text("Sideways, the grid also shows −10% and +10%.", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 6.dp))

    SubLabel("Payoff at the first expiry")
    val curve = Structures.payoff(legs, m, spots)
    val be = breakevens.joinToString(", ") { plain(it, 1) }.ifEmpty { "none in this range" }
    val low = curve.first().second
    val high = curve.last().second
    Plot(
        Shape.Points(curve.map { it.first }.toDoubleArray(), curve.map { it.second }.toDoubleArray(), joined = true, zero = true),
        xLabel = "spot", yLabel = "P&L",
        spoken = "Payoff at the first expiry: breakeven $be; ${whole(low)} at ${plain(curve.first().first, 0)}, ${whole(high)} at ${plain(curve.last().first, 0)}.",
        modifier = Modifier.padding(top = 8.dp), height = if (wide) 150 else 130
    )
    Text("Breakeven: $be", color = P.Muted, style = SlothType.Small, modifier = Modifier.padding(top = 6.dp))
}
