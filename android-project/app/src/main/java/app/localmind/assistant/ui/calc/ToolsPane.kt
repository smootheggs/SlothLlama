package app.localmind.assistant.ui.calc

import app.localmind.assistant.ui.theme.SlothShapes
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.localmind.assistant.domain.calc.CashFlows
import app.localmind.assistant.domain.calc.Tools
import app.localmind.assistant.domain.math.MathEngine
import app.localmind.assistant.domain.tools.Units
import app.localmind.assistant.ui.theme.SlothFonts
import app.localmind.assistant.ui.theme.SlothPalette as P
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The tools, with a line each on what they're for. */
enum class CalcTool(val label: String, val line: String) {
    SOLVE("Solve", "an equation in x in a range, or up to four linear equations together"),
    STATS("Statistics", "a list's mean, median, spread and quartiles; a straight-line fit for pairs"),
    PROBABILITY("Probability", "normal (and its inverse), binomial and Poisson chances"),
    FINANCE("Finance", "time value of money: N, I/Y, PV, PMT, FV, as on a BA II Plus; cash flows: NPV, IRR"),
    UNITS("Units and constants", "conversions (troy ounces included) and the physical constants")
}

/**
 * (1.58) The calculator's tools. The list and the open tool side by side on a wide screen, one at
 * a time on a phone. Every number box takes a sum too (6/12 for a monthly rate).
 */
@Composable
fun ToolsPane(
    onGraph: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    onAskTutor: ((String) -> Unit)? = null,
    /** (1.62) Econometrics, a workspace of its own: reached from here (and SlothDesk), not Home. */
    onEconometrics: (() -> Unit)? = null
) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val tool = open?.let { name -> CalcTool.entries.firstOrNull { it.name == name } }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        val list = @Composable { m: Modifier ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CalcTool.entries.forEach { t -> ToolRow(t, t == tool) { open = t.name } }
                onEconometrics?.let { go -> ToolRow(ECONOMETRICS, ECONOMETRICS_LINE, chosen = false, opens = true, onClick = go) }
            }
        }
        val form = @Composable { t: CalcTool, m: Modifier ->
            Column(m, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!wide) Box(Modifier.heightIn(min = 44.dp).clickable(role = Role.Button) { open = null }, contentAlignment = Alignment.CenterStart) {
                    Text("‹ All tools", color = P.Accent, fontSize = 14.sp)
                }
                Text(t.label, color = P.Text, lineHeight = 24.sp, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
                when (t) {
                    CalcTool.SOLVE -> SolveForm(onGraph, onAskTutor)
                    CalcTool.STATS -> StatsForm()
                    CalcTool.PROBABILITY -> ProbabilityForm()
                    CalcTool.FINANCE -> FinanceForm()
                    CalcTool.UNITS -> UnitsForm()
                }
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                list(Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState()))
                Box(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    if (tool != null) form(tool, Modifier.widthIn(max = 640.dp))
                    else Text("Pick a tool on the left.", color = P.Faint, fontSize = 14.sp)
                }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 16.dp)) {
                if (tool == null) list(Modifier.fillMaxWidth()) else form(tool, Modifier.fillMaxWidth())
            }
        }
    }
}

private const val ECONOMETRICS = "Econometrics"
private const val ECONOMETRICS_LINE = "regressions on your data: robust errors, tests and checks, models side by side"

@Composable
private fun ToolRow(t: CalcTool, chosen: Boolean, onClick: () -> Unit) = ToolRow(t.label, t.line, chosen, opens = false, onClick = onClick)

/** [opens]: the row leads to a screen of its own, so it says so with a ›. */
@Composable
private fun ToolRow(label: String, line: String, chosen: Boolean, opens: Boolean, onClick: () -> Unit) {
    val shape = SlothShapes.Card
    Column(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(shape).background(if (chosen) P.AccentSoft else P.Card)
            .border(1.dp, if (chosen) P.Accent.copy(alpha = 0.5f) else P.Border, shape)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(if (opens) "$label  ›" else label, color = P.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Text(line, color = P.Muted, fontSize = 13.sp)
    }
}

// --- small pieces ---

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, lines: Int = 1, hint: String = "") {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(4_000)) },
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        placeholder = { if (hint.isNotEmpty()) Text(hint, color = P.Faint) },
        singleLine = lines == 1,
        minLines = lines,
        textStyle = TextStyle(color = P.Text, fontSize = 16.sp, fontFamily = SlothFonts.Mono),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = P.Text, unfocusedTextColor = P.Text,
            focusedBorderColor = P.Accent, unfocusedBorderColor = P.Control, cursorColor = P.Accent,
            focusedLabelColor = P.Accent, unfocusedLabelColor = P.Muted
        )
    )
}

@Composable
private fun Answer(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = P.Muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value, color = P.Text, fontSize = 16.sp, fontFamily = SlothFonts.Mono)
    }
}

@Composable
private fun Note(text: String, color: Color = P.Faint) = Text(text, color = color, fontSize = 13.sp)

@Composable
private fun Card(content: @Composable () -> Unit) {
    val shape = SlothShapes.Card
    Column(Modifier.fillMaxWidth().clip(shape).background(P.Card).border(1.dp, P.Border, shape).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
}

@Composable
private fun Choice(options: List<String>, chosen: Int, onPick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEachIndexed { i, o ->
            val on = i == chosen
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(SlothShapes.Round)
                    .background(if (on) P.AccentSoft else Color.Transparent)
                    .border(1.dp, if (on) P.Accent.copy(alpha = 0.5f) else P.BorderStrong, SlothShapes.Round)
                    .clickable(role = Role.Button) { onPick(i) }.semantics { role = Role.Tab }.padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) { Text(o, color = if (on) P.Accent else P.Text, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
private fun Action(label: String, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 44.dp).clip(SlothShapes.Round).background(P.Accent).clickable(role = Role.Button, onClick = onClick)
            .semantics { role = Role.Button }.padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = P.OnAccent, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
}

private fun f(v: Double, digits: Int = 10) = MathEngine.format(v, digits)

// --- Solve ---

private const val SOLVE_PAUSE_MS = 250L

@Composable
private fun SolveForm(onGraph: (List<String>) -> Unit, onAskTutor: ((String) -> Unit)?) {
    var text by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableStateOf("-10") }
    var to by rememberSaveable { mutableStateOf("10") }
    Field("Equation, or one per line for a system", text, { text = it }, lines = 3, hint = "x² ⁄ 4 − 1 = sin x")
    val single = text.lines().count { it.isNotBlank() } <= 1
    if (single) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field("From", from, { from = it }, Modifier.weight(1f))
            Field("To", to, { to = it }, Modifier.weight(1f))
        }
    }
    if (text.isBlank()) {
        Note("Write x² − 2 = 0 (or just x² − 2), or a system like 2x + 3y = 7 and x − y = 1 on two lines.")
        return
    }
    val lo = Tools.number(from) ?: -10.0
    val hi = Tools.number(to) ?: 10.0
    // (1.60) Solved off the main thread, a moment after typing stops: a wide range takes a while.
    val solving by produceState<Tools.Solved?>(null, text, lo, hi) {
        delay(SOLVE_PAUSE_MS)
        value = withContext(Dispatchers.Default) { Tools.solve(text, lo, hi) }
    }
    val solved = solving ?: run {
        Card { Note("Solving…", P.Muted) }
        return
    }
    Card {
        when (val r = solved) {
            is Tools.Solved.Roots -> {
                if (r.xs.isEmpty()) Note("No solutions between ${f(r.from)} and ${f(r.to)}. Try a wider range.", P.Muted)
                r.xs.take(20).forEach { Answer("x ≈", f(it)) }
                if (r.xs.size > 20) Note("And ${r.xs.size - 20} more.")
                // (1.60) "At least" when a closer look kept finding more.
                if (r.complete) Note("${r.xs.size} ${if (r.xs.size == 1) "solution" else "solutions"} between ${f(r.from)} and ${f(r.to)}, to about 12 digits.")
                else Note("At least ${r.xs.size} solutions between ${f(r.from)} and ${f(r.to)}: they're too close together to find them all in a range this wide. Narrow the range to see every one.", P.Warning)
            }
            is Tools.Solved.System -> r.values.forEach { (k, v) -> Answer("$k =", f(v)) }
            is Tools.Solved.Problem -> Note(r.why, P.Warning)
        }
    }
    // One under the other: side by side they don't fit a phone.
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (single) Action("Show on the graph") { onGraph(text.split("=", limit = 2).map { it.trim() }.filter { it.isNotEmpty() }) }
        // (1.59) The equation and the app's answers, written into the maths tutor's chat box.
        if (onAskTutor != null && solved !is Tools.Solved.Problem) {
            val found = when (solved) {
                is Tools.Solved.Roots -> if (solved.xs.isEmpty()) "The app found no solutions between ${f(solved.from, 6)} and ${f(solved.to, 6)}."
                    else "The app found x ≈ ${solved.xs.take(6).joinToString(", ") { f(it, 6) }}."
                is Tools.Solved.System -> "The app found " + solved.values.entries.joinToString(", ") { "${it.key} = ${f(it.value, 6)}" } + "."
                is Tools.Solved.Problem -> ""
            }
            val what = text.lines().filter { it.isNotBlank() }.joinToString(" and ") { it.trim() }
            Action("Ask") { onAskTutor("Help me solve $what by hand. $found Don't tell me the steps yet: ask me what to try first.") }
        }
    }
}

// --- Statistics ---

@Composable
private fun StatsForm() {
    var pairs by rememberSaveable { mutableStateOf(0) }
    var text by rememberSaveable { mutableStateOf("") }
    Choice(listOf("One list", "Pairs: x y per line"), pairs) { pairs = it }
    Field(if (pairs == 0) "Numbers" else "Pairs", text, { text = it }, lines = 5, hint = if (pairs == 0) "2, 4, 4, 4, 5, 5, 7, 9" else "1 2\n2 4.1\n3 5.9")
    if (text.isBlank()) return
    Card {
        if (pairs == 0) {
            val s = Tools.numbers(text)?.let(Tools::summary)
            if (s == null) { Note("Couldn't read every number. Separate them with commas, spaces or new lines.", P.Warning); return@Card }
            Answer("Count", "${s.n}")
            Answer("Mean", f(s.mean))
            Answer("Median", f(s.median))
            Answer("Sample sd (n − 1)", s.sampleSd?.let { f(it) } ?: "—")
            Answer("Population sd (n)", f(s.populationSd))
            Answer("Lowest · highest", "${f(s.min)} · ${f(s.max)}")
            Answer("Quartiles Q1 · Q3", "${f(s.q1)} · ${f(s.q3)}")
            Answer("Sum", f(s.sum))
            Note("Quartiles interpolate between values, as most spreadsheets do.")
        } else {
            val pts = Tools.pairs(text)
            val fit = pts?.let(Tools::linear)
            when {
                pts == null -> Note("Each line needs two numbers: x then y.", P.Warning)
                fit == null -> Note("A fit needs at least two points with different x.", P.Warning)
                else -> {
                    Answer("Points", "${fit.n}")
                    Answer("y = a + b·x: a", f(fit.intercept))
                    Answer("b (slope)", f(fit.slope))
                    Answer("r", f(fit.r, 6))
                    Answer("r²", f(fit.r2, 6))
                }
            }
        }
    }
}

// --- Probability ---

@Composable
private fun ProbabilityForm() {
    var kind by rememberSaveable { mutableStateOf(0) }
    Choice(listOf("Normal", "Binomial", "Poisson"), kind) { kind = it }
    when (kind) {
        0 -> {
            var mu by rememberSaveable { mutableStateOf("0") }
            var sigma by rememberSaveable { mutableStateOf("1") }
            var a by rememberSaveable { mutableStateOf("") }
            var b by rememberSaveable { mutableStateOf("1.96") }
            var p by rememberSaveable { mutableStateOf("0.95") }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Mean μ", mu, { mu = it }, Modifier.weight(1f))
                Field("Spread σ", sigma, { sigma = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("From (blank: −∞)", a, { a = it }, Modifier.weight(1f))
                Field("To (blank: ∞)", b, { b = it }, Modifier.weight(1f))
            }
            val m = Tools.number(mu); val s = Tools.number(sigma)
            Card {
                if (m == null || s == null || s <= 0) { Note("μ needs a number and σ a number above 0.", P.Warning); return@Card }
                val lo = Tools.number(a)?.let { Tools.normalCdf(it, m, s) } ?: 0.0
                val hi = Tools.number(b)?.let { Tools.normalCdf(it, m, s) } ?: 1.0
                Answer("P(${a.ifBlank { "−∞" }} ≤ X ≤ ${b.ifBlank { "∞" }})", f(hi - lo, 8))
                Answer("P(X above ${b.ifBlank { "∞" }})", f(1 - hi, 8))
            }
            Field("Inverse: chance p, for the x below it", p, { p = it })
            Card {
                val q = Tools.number(p)
                val x = if (m != null && s != null && s > 0 && q != null) Tools.normalInverse(q, m, s) else null
                if (x == null) Note("p needs to be between 0 and 1, not 0 or 1.", P.Warning)
                else {
                    Answer("x with P(X ≤ x) = ${f(q!!, 6)}", f(x, 8))
                    if (m == 0.0 && s == 1.0) Note("A z-score: 1.645 for 95% one-sided, 1.960 for 95% two-sided, 2.326 for 99% one-sided.")
                }
            }
        }
        1, 2 -> {
            val binomial = kind == 1
            var n by rememberSaveable(kind) { mutableStateOf(if (binomial) "10" else "") }
            var p by rememberSaveable(kind) { mutableStateOf(if (binomial) "0.5" else "3") }
            var k1 by rememberSaveable(kind) { mutableStateOf("5") }
            var k2 by rememberSaveable(kind) { mutableStateOf("5") }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (binomial) Field("Trials n", n, { n = it }, Modifier.weight(1f))
                Field(if (binomial) "Chance p" else "Mean λ", p, { p = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("From k", k1, { k1 = it }, Modifier.weight(1f))
                Field("To k", k2, { k2 = it }, Modifier.weight(1f))
            }
            Card {
                val pv = Tools.number(p)
                val lo = Tools.number(k1)?.toInt()
                val hi = Tools.number(k2)?.toInt()
                val nv = if (binomial) Tools.number(n)?.toInt() else null
                val pmf = when {
                    pv == null || lo == null || hi == null -> null
                    binomial -> nv?.let { Tools.binomial(it, pv) }
                    else -> Tools.poisson(pv, maxOf(hi, 0).coerceAtMost(100_000))
                }
                if (pmf == null || lo == null || hi == null || hi < lo) { Note(if (binomial) "n needs a whole number, p a chance from 0 to 1, and From no more than To." else "λ needs a number above 0, and From no more than To.", P.Warning); return@Card }
                val sum = (maxOf(lo, 0)..minOf(hi, pmf.lastIndex)).sumOf { pmf[it] }
                Answer(if (lo == hi) "P(X = $lo)" else "P($lo ≤ X ≤ $hi)", f(sum, 8))
                if (lo == hi && lo in pmf.indices) Answer("P(X ≤ $lo)", f((0..lo).sumOf { pmf[it] }, 8))
                if (binomial && nv != null) {
                    Answer("Mean · sd", "${f(nv * pv!!, 6)} · ${f(kotlin.math.sqrt(nv * pv * (1 - pv)), 6)}")
                } else {
                    Answer("Mean · sd", "${f(pv!!, 6)} · ${f(kotlin.math.sqrt(pv), 6)}")
                }
            }
        }
    }
}

// --- Finance ---

@Composable
private fun FinanceForm() {
    var mode by rememberSaveable { mutableStateOf(0) }
    Choice(listOf("Time value", "Cash flows"), mode) { mode = it }
    if (mode == 0) TvmForm() else CashFlowsForm()
}

/**
 * (2.62) A cash-flow worksheet, as on a BA II Plus's CF key: one flow a period, the first now;
 * NPV at a rate, IRR, and when the running total turns positive.
 */
@Composable
private fun CashFlowsForm() {
    var text by rememberSaveable { mutableStateOf("-1000\n300\n400\n500") }
    var rate by rememberSaveable { mutableStateOf("10") }
    Note("One flow a period, the first now. Money you pay is negative. One a line, or separated by commas.")
    Field("Flows", text, { text = it }, lines = 5, hint = "-1000\n300\n400\n500")
    Field("Discount rate % per period", rate, { rate = it })
    val parts = text.split('\n', ',', ';').map { it.trim() }.filter { it.isNotEmpty() }
    val flows = parts.map { Tools.number(it) }
    when {
        parts.isEmpty() -> Unit
        flows.any { it == null } -> Note("Each flow must be a number (a sum like 300*4 is fine).", P.Warning)
        flows.size < 2 -> Note("Give at least two flows: what it costs now and what comes back.", P.Warning)
        else -> {
            val cf = flows.map { it!! }
            val r = Tools.number(rate)
            // (2.64) Every IRR, not only the lowest: with several, none of them is the answer.
            val irrs = CashFlows.irrs(cf)
            Card {
                if (r != null) Answer("NPV at ${f(r, 6)}%", f(CashFlows.npv(r / 100, cf), 10))
                when (irrs.size) {
                    0 -> Answer("IRR", "No real IRR")
                    1 -> Answer("IRR", f(irrs[0] * 100, 6) + "%")
                    else -> Answer("IRRs", irrs.joinToString(", ") { f(it * 100, 6) + "%" })
                }
                Answer("Payback (simple)", CashFlows.payback(cf)?.let { "in period $it" } ?: "Never")
                if (r != null) Answer("Payback (discounted at ${f(r, 6)}%)", CashFlows.discountedPayback(r / 100, cf)?.let { "in period $it" } ?: "Never")
            }
            if (irrs.size > 1) Note("These flows change sign more than once, so the IRR isn't unique: judge them by the NPV at your own rate.", P.Warning)
            if (irrs.isEmpty()) Note("No IRR: the flows need both money paid and money back, and a rate between −99% and 1,000% that makes them net to nothing.")
        }
    }
}

@Composable
private fun TvmForm() {
    val values = Tools.Tvm.entries.associateWith { e -> rememberSaveable(e.name) { mutableStateOf(when (e) { Tools.Tvm.N -> "360"; Tools.Tvm.RATE -> "6/12"; Tools.Tvm.PV -> "200000"; Tools.Tvm.PMT -> ""; Tools.Tvm.FV -> "0" }) } }
    var begin by rememberSaveable { mutableStateOf(false) }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }
    Note("Money you receive is positive and money you pay is negative, as on a BA II Plus. I/Y is per period: 6/12 for 6% a year paid monthly.")
    Choice(listOf("Payments at the end", "At the start (BGN)"), if (begin) 1 else 0) { begin = it == 1 }
    Tools.Tvm.entries.forEach { e ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(e.label, values.getValue(e).value, { values.getValue(e).value = it }, Modifier.weight(1f))
            Box(
                Modifier.heightIn(min = 44.dp).clip(SlothShapes.Round).border(1.dp, P.BorderStrong, SlothShapes.Round)
                    .clickable(role = Role.Button) {
                        val get = { t: Tools.Tvm -> Tools.number(values.getValue(t).value) }
                        val result = Tools.tvm(e, get(Tools.Tvm.N), get(Tools.Tvm.RATE), get(Tools.Tvm.PV), get(Tools.Tvm.PMT), get(Tools.Tvm.FV), begin)
                        if (result == null) problem = "Fill in the other four to find ${e.label}; some mixes have no answer (paying and receiving the same way, say)."
                        else { problem = null; values.getValue(e).value = MathEngine.format(result, 10).replace(",", "").replace("−", "-") }
                    }
                    .semantics { role = Role.Button }.padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) { Text("Find", color = P.Accent, fontSize = 13.sp) }
        }
    }
    problem?.let { Note(it, P.Warning) }
}

// --- Units ---

@Composable
private fun UnitsForm() {
    var text by rememberSaveable { mutableStateOf("") }
    Field("Convert", text, { text = it }, hint = "1 troy ounce in g, 350 F to C, 5 miles in km")
    if (text.isNotBlank()) {
        Card {
            val r = Units.find(text)
            if (r == null) Note("Write an amount, a unit and the unit to change it to: 5 miles in km.", P.Warning) else Text(r.label, color = P.Text, fontSize = 16.sp, fontFamily = SlothFonts.Mono)
        }
    }
    Text("Constants", color = P.Muted, style = app.localmind.assistant.ui.theme.SlothType.Section, modifier = Modifier.padding(top = 8.dp))
    Card {
        Tools.CONSTANTS.forEach { (name, value, unit) ->
            Column(Modifier.padding(vertical = 4.dp)) {
                Text(name, color = P.Muted, fontSize = 13.sp)
                Text("$value $unit", color = P.Text, fontSize = 15.sp, fontFamily = SlothFonts.Mono)
            }
        }
    }
}
