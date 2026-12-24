package app.localmind.assistant.ui.edition

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.domain.edition.EdStory
import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.Quote
import app.localmind.assistant.domain.edition.QuotesOut
import app.localmind.assistant.domain.edition.Ticker
import app.localmind.assistant.domain.edition.TickerChip
import app.localmind.assistant.ui.settings.ToggleRow
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.trading.Field
import app.localmind.assistant.ui.trading.Pill
import app.localmind.assistant.ui.trading.QuietButton
import java.time.ZoneId

/*
 * (2.13) The moving ticker under the masthead, a symbol's sheet, ticker chips on stories, your
 * tickers in the news, and the ticker's settings page. Prices come from the Lobster through the
 * mailbox (quotes.lobster); SlothLlama never goes online for them.
 */

/** Whether Android's "remove animations" is on: then the ticker stands still. */
@Composable
private fun animationsOff(): Boolean {
    val context = LocalContext.current
    return remember {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
}

/**
 * The ticker: moving, each symbol with its price and move; a tap stops it, and stopped it scrolls
 * by hand and each symbol opens its sheet. Under it, where the prices are from and when.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TickerBand(quotes: QuotesOut?, setup: EditionSetup, onSymbol: (String) -> Unit) {
    val plan = setup.plan.ticker
    val still = animationsOff()
    var paused by rememberSaveable { mutableStateOf(false) }
    val shown = quotes?.quotes.orEmpty().filter { it.symbol in plan.symbols }.sortedBy { plan.symbols.indexOf(it.symbol) }
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        HorizontalDivider(color = P.Border)
        if (shown.isEmpty()) {
            Text(
                quotes?.problem?.takeIf { it.isNotBlank() }?.let { "The ticker: $it" } ?: "The ticker waits for the Lobster's first prices.",
                color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(vertical = 8.dp)
            )
        } else {
            val moving = !paused && !still
            Row(
                Modifier.fillMaxWidth().heightIn(min = 40.dp)
                    // (2.15) Moving, the band draws in a layer of its own, so each frame of it redraws only
                    // the band and not the paper around it.
                    .then(if (moving) Modifier.clickable(onClickLabel = "Stop the ticker") { paused = true }.graphicsLayer { }.basicMarquee(iterations = Int.MAX_VALUE) else Modifier.horizontalScroll(rememberScrollState())),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                shown.forEach { q -> BandItem(q, if (moving) null else ({ onSymbol(q.symbol) })) }
            }
        }
        HorizontalDivider(color = P.Border)
        if (quotes != null && shown.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Ticker.line(quotes, plan, ZoneId.systemDefault()), color = P.Faint, style = SlothType.Small, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!still) {
                    Text(
                        if (paused) "Move" else "Stop", color = P.Accent, style = SlothType.Small,
                        modifier = Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button) { paused = !paused }.padding(horizontal = 8.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BandItem(q: Quote, onClick: (() -> Unit)?) {
    val pct = Ticker.pct(q)
    val color = when { pct == null || pct == 0.0 -> P.Muted; pct > 0 -> P.Success; else -> P.Danger }
    Row(
        (if (onClick != null) Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClickLabel = "Open ${Ticker.label(q.symbol)}", onClick = onClick) else Modifier)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(Ticker.label(q.symbol), color = P.Text, style = SlothType.Small, fontWeight = FontWeight.Medium)
        Text(" " + Ticker.price(q), color = P.Text, style = SlothType.Small)
        if (pct != null) Text(" " + (if (pct > 0) "▲" else if (pct < 0) "▼" else "") + "%.1f%%".format(java.util.Locale.ENGLISH, kotlin.math.abs(pct)), color = color, style = SlothType.Small)
    }
}

/** Ticker chips under a story's headline: each symbol it names, with its move; a tap opens the symbol. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TickerChips(chips: List<TickerChip>, onSymbol: (String) -> Unit) {
    if (chips.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        chips.forEach { c ->
            Row(
                Modifier.heightIn(min = 32.dp).clip(RoundedCornerShape(16.dp)).border(1.dp, P.Border, RoundedCornerShape(16.dp))
                    .clickable(role = Role.Button, onClickLabel = "Open ${c.label}") { onSymbol(c.symbol) }.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(c.label, color = P.Text, style = SlothType.Small, fontWeight = FontWeight.Medium)
                if (c.move.isNotBlank()) Text(" " + c.move, color = when (c.up) { true -> P.Success; false -> P.Danger; null -> P.Muted }, style = SlothType.Small)
            }
        }
    }
}

/** "Your tickers in the news": each symbol with the stories that name it; a tap opens the story. */
@Composable
internal fun TickersInNews(items: List<Pair<String, EdStory>>, onStory: (EdStory) -> Unit, modifier: Modifier = Modifier) {
    if (items.isEmpty()) return
    Column(modifier.fillMaxWidth()) {
        SectionHead("Your tickers in the news", "${items.size}")
        items.forEach { (s, st) ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) { onStory(st) }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(Ticker.label(s), color = P.Accent, style = SlothType.Small, fontWeight = FontWeight.Medium, modifier = Modifier.widthIn(min = 72.dp))
                Text(st.title, color = P.Text, style = SlothType.Body.copy(fontFamily = SERIF), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Today's looks as a line, with yesterday's close (or the day's first price) dashed across. */
@Composable
internal fun Sparkline(q: Quote, modifier: Modifier = Modifier) {
    val pts = q.points.filter { it.size == 2 }
    if (pts.size < 2) return
    val up = (Ticker.pct(q) ?: 0.0) >= 0
    val line = if (up) P.Success else P.Danger
    val dash = P.BorderStrong
    Canvas(modifier.fillMaxWidth().height(64.dp).semantics { contentDescription = "Today so far" }) {
        val xs = pts.map { it[0] }
        val ys = pts.map { it[1] } + listOfNotNull(q.ref.takeIf { it > 0 })
        val x0 = xs.min(); val x1 = xs.max().coerceAtLeast(x0 + 1)
        val y0 = ys.min(); val y1 = ys.max().coerceAtLeast(y0 + 1e-9)
        fun x(v: Double) = ((v - x0) / (x1 - x0) * size.width).toFloat()
        fun y(v: Double) = (size.height - (v - y0) / (y1 - y0) * (size.height - 8f) - 4f).toFloat()
        if (q.ref > 0) {
            drawLine(dash, Offset(0f, y(q.ref)), Offset(size.width, y(q.ref)), strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
        }
        val path = Path().apply {
            pts.forEachIndexed { i, p -> if (i == 0) moveTo(x(p[0]), y(p[1])) else lineTo(x(p[0]), y(p[1])) }
        }
        drawPath(path, line, style = Stroke(width = 2.dp.toPx()))
    }
}

/**
 * A symbol's sheet: its price and move, today's range, today's line, the last month from
 * SlothDesk's closes, the stories in today's paper that name it, and Follow in the news, its names
 * and Remove.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SymbolSheet(
    symbol: String,
    quote: Quote?,
    month: Ticker.Month?,
    stories: List<EdStory>,
    names: List<String>,
    onStory: (EdStory) -> Unit,
    onFollow: () -> Unit,
    onNamesChange: (List<String>) -> Unit,
    onRemove: () -> Unit
) {
    var naming by remember(symbol) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(Ticker.label(symbol), color = P.Text, style = SlothType.Heading)
        if (quote == null) {
            Text("No price yet: it comes with the Lobster's next look.", color = P.Faint, style = SlothType.Small)
        } else {
            val pct = Ticker.pct(quote)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(Ticker.price(quote), color = P.Text, style = SlothType.Display.copy(fontWeight = FontWeight.Medium))
                if (pct != null) {
                    Text(
                        "  " + "%+,.2f".format(java.util.Locale.ENGLISH, quote.last - quote.ref) + " (" + Ticker.move(quote) + ")",
                        color = if (pct >= 0) P.Success else P.Danger, style = SlothType.Body, modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
            }
            val at = java.time.Instant.ofEpochMilli(quote.at).atZone(ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
            Text(
                listOfNotNull(
                    (if (Ticker.isUs(symbol)) "IEX " else "") + at,
                    if (quote.low > 0 && quote.high > 0) "day " + Ticker.price(quote.copy(last = quote.low)) + " – " + Ticker.price(quote.copy(last = quote.high)) else null,
                    if (quote.ref > 0) "against ${quote.refIs.ifBlank { "the close" }} " + Ticker.price(quote.copy(last = quote.ref)) else null
                ).joinToString(" · "),
                color = P.Faint, style = SlothType.Small
            )
            Sparkline(quote, Modifier.padding(top = 4.dp))
            if (quote.points.size >= 2) Text("Today so far, from the ticker's own looks.", color = P.Faint, style = SlothType.Small)
        }
        if (month != null) {
            Text(
                "Last month (SlothDesk's closes): " + "%+.1f%%".format(java.util.Locale.ENGLISH, month.pct) +
                    " · highest close " + "%,.2f".format(java.util.Locale.ENGLISH, month.high) + " on " + month.highOn,
                color = P.Muted, style = SlothType.Small
            )
        }
        Text("In today's paper · ${stories.size}", color = P.Text, style = SlothType.Body, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 6.dp))
        if (stories.isEmpty()) Text("None names it" + if (names.isNotEmpty()) " (${names.joinToString(", ")})." else ".", color = P.Faint, style = SlothType.Small)
        stories.take(8).forEach { st ->
            Text(
                st.title, color = P.Text, style = SlothType.Body.copy(fontFamily = SERIF), maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { onStory(st) }.padding(vertical = 6.dp)
            )
        }
        FlowRow(Modifier.padding(top = 6.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuietButton("Follow in the news") { onFollow() }
            QuietButton("Names: " + names.joinToString(", ").ifBlank { "none" }.take(40)) { naming = !naming }
            QuietButton("Remove", muted = true) { onRemove() }
        }
        if (naming) WordChips("Names", "how a story names it", names, onNamesChange)
    }
}

/** Settings → Ticker: its symbols, how often, when, what it costs of Tiingo's free plan, and your tickers in the news. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TickerPage(setup: EditionSetup, vm: EditionViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val plan = setup.plan.ticker
    var adding by rememberSaveable { mutableStateOf("") }
    var naming by rememberSaveable { mutableStateOf<String?>(null) }
    val lobsterVersion by vm.lobsterVersion.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 48.dp)) {
        Column(Modifier.widthIn(max = 720.dp)) {
            EditorHead("Ticker", "Prices under the masthead, from the Lobster", onBack = onBack) {}
            Text(
                "The Lobster looks at Tiingo with the key it already keeps (SlothLobster settings, Market data) and leaves the prices in the " +
                    "mailbox; SlothLlama never goes online for them." + if (lobsterVersion?.let { app.localmind.assistant.domain.edition.Editions.lobsterAtLeast(it, 1, 30) } != true) " Needs SlothLobster 1.30." else "",
                color = P.Faint, style = SlothType.Small
            )
            Caption("On the ticker")
            if (plan.symbols.isEmpty()) Text("Nothing yet: the ticker is hidden.", color = P.Faint, style = SlothType.Small)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                plan.symbols.forEach { s -> Pill("${Ticker.label(s)}  ×", selected = true, quiet = true, small = true) { vm.removeSymbol(s) } }
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Box(Modifier.weight(1f)) { Field("Add a symbol", adding, "GLD, fx:EURUSD, crypto:BTCUSD") { adding = it.take(24) } }
                QuietButton("Add") { adding.split(',', ' ').filter { it.isNotBlank() }.forEach(vm::addSymbol); adding = "" }
            }
            Text("US tickers from IEX (big stocks and ETFs move quickly there; thinly traded ones can lag). FX and crypto from Tiingo. Up to 20.", color = P.Faint, style = SlothType.Small)

            Caption("How often")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Ticker.EVERY.forEach { m -> Pill("$m min", selected = plan.everyMin == m, quiet = true, small = true) { vm.setTickerEvery(m) } }
            }
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Market hours", selected = !plan.allDay, quiet = true, small = true) { vm.setTickerAllDay(false) }
                Pill("Around the clock", selected = plan.allDay, quiet = true, small = true) { vm.setTickerAllDay(true) }
            }
            val (day, hour) = Ticker.requests(plan)
            Text(
                "Crypto is looked at around the clock either way. While the Lobster stays awake it looks as often as you say; asleep, every 15 minutes. " +
                    if (plan.symbols.isEmpty()) "" else "About $day of Tiingo's ${"%,d".format(Ticker.FREE_DAILY)} free requests a day, $hour of its ${Ticker.FREE_HOURLY} an hour." +
                        if (day > Ticker.FREE_DAILY || hour > Ticker.FREE_HOURLY) " That's over the free plan: look less often." else "",
                color = if (day > Ticker.FREE_DAILY || hour > Ticker.FREE_HOURLY) P.Warning else P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 6.dp)
            )

            Caption("Your tickers in the news")
            ToggleRow("Chips on stories", "A story that names one of your symbols shows it, with its move.", setup.tickerChips, vm::setTickerChips)
            ToggleRow("A part of their own", "After the top stories: each symbol with the stories that name it.", setup.tickerPart, vm::setTickerPart)
            Text("A story names a symbol when its headline or summary has one of the symbol's names. Tap a symbol to set its names.", color = P.Faint, style = SlothType.Small)
            FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                plan.symbols.forEach { s ->
                    Pill("${Ticker.label(s)}: " + Ticker.names(setup, s).joinToString(", ").ifBlank { "no names" }.take(40), selected = naming == s, quiet = true, small = true) {
                        naming = if (naming == s) null else s
                    }
                }
            }
            naming?.takeIf { it in plan.symbols }?.let { s ->
                WordChips("${Ticker.label(s)}'s names", if (s in setup.tickerNames) "yours" else "built in; change them to make them yours", Ticker.names(setup, s)) { vm.setTickerNames(s, it) }
                if (s in setup.tickerNames) Row { QuietButton("Back to the built-in names", muted = true) { vm.setTickerNames(s, emptyList()) } }
            }
        }
    }
}
