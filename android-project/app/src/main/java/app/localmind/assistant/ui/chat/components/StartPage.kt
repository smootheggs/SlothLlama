package app.localmind.assistant.ui.chat.components

import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import android.icu.util.ChineseCalendar
import android.icu.util.Calendar as IcuCalendar
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.localmind.assistant.domain.persona.ChineseScript
import app.localmind.assistant.domain.persona.Persona
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (1.75) An empty chat: who you're talking to (the persona's badge, name and line) and a few
 * things to try, as cards, two across when there's room. The date, the hello and the ways in
 * (Continue, Flashcards) are Home's now, so this page is short enough to sit above the message
 * box even on a tablet held sideways. (2.29) The ideas change with each new chat, and one or two
 * may come from your own things, with a small line saying where; Others shows another set.
 */
@Composable
fun StartPage(
    persona: Persona,
    suggestions: List<app.localmind.assistant.domain.chat.Starter>,
    onSuggestion: (String) -> Unit,
    onOthers: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    /**
     * (2.82) In a bubble: no header (the writing box's chip names the persona), one quiet line
     * and two things to try as chips, at the foot, so the box sits close above the keyboard.
     */
    compact: Boolean = false
) {
    if (compact) {
        Column(
            modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom)
        ) {
            Text(
                persona.tagline.ifBlank { "Private, on this device." }, color = P.Faint, style = SlothType.Small,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                suggestions.take(2).forEach { s ->
                    Text(
                        s.text, color = P.Text, style = SlothType.Small, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).heightIn(min = 44.dp).clip(SlothShapes.Field)
                            .border(1.dp, P.Control, SlothShapes.Field)
                            .clickable(role = Role.Button, onClickLabel = "Send this") { onSuggestion(s.text) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        }
        return
    }
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val perRow = if (maxWidth >= TWO_ACROSS) 2 else 1
        val shown = suggestions.take(if (perRow == 2) 4 else 3)
        Column(
            Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(56.dp).clip(CircleShape).background(P.AccentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Text(persona.badge, color = P.Accent, style = SlothType.Title, maxLines = 1)
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(persona.name, color = P.Text, style = SlothType.Display.copy(fontWeight = FontWeight.SemiBold), maxLines = 2,
                        modifier = Modifier.semantics { heading() })
                    Text(
                        persona.tagline.ifBlank { "Ask anything. Private, on this device." },
                        color = P.Muted, style = SlothType.Small, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (shown.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Try asking", color = P.Muted, style = SlothType.Section, modifier = Modifier.weight(1f).semantics { heading() })
                        if (onOthers != null) {
                            Row(
                                Modifier
                                    .heightIn(min = 44.dp)
                                    .clip(SlothShapes.Field)
                                    .clickable(role = Role.Button, onClickLabel = "Show other ideas", onClick = onOthers)
                                    .padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.Refresh, contentDescription = null,
                                    tint = P.Muted, modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Others", color = P.Muted, style = SlothType.Small)
                            }
                        }
                    }
                    shown.chunked(perRow).forEach { row ->
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { s -> Starter(s.text, s.from, Modifier.weight(1f).fillMaxHeight()) { onSuggestion(s.text) } }
                            repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

/** A thing to try: the prompt in a card; a tap sends it. (2.29) [from] says where a personal one came from. */
@Composable
private fun Starter(prompt: String, from: String?, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .heightIn(min = 64.dp)
            .clip(SlothShapes.Card)
            .border(1.dp, P.Border, SlothShapes.Card)
            .clickable(role = Role.Button, onClickLabel = "Send this", onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Column {
            if (from != null) Text(from, color = P.Faint, style = SlothType.Small, maxLines = 1)
            Text(prompt, color = P.Text, style = SlothType.Body, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** From this width the things to try go two across. */
private val TWO_ACROSS = 520.dp

// --- Greeting -------------------------------------------------------------------------------

private val HELLOS = mapOf(
    "night" to listOf("Still up?" to "I'll keep things quiet. 🌙", "A late one." to "Short and gentle, then. 🌙", "Night owl hours." to "No rush at all. 🦉"),
    "morning" to listOf("Good morning." to "Slow and steady today? 🦥", "Morning." to "Coffee first, curiosity second. ☕", "Good morning." to "Take your time, I'm here. 🌱"),
    "afternoon" to listOf("Good afternoon." to "Nothing here is in a hurry. 🦥", "Afternoon." to "What's on your mind? 🍵", "Good afternoon." to "A good hour for a little practice. 🌿"),
    "evening" to listOf("Good evening." to "Settle in. 🕯️", "Evening." to "Feet up, mind open. 🌙", "Good evening." to "Glad you're here. 🍃")
)

internal fun slothHello(now: Long): Pair<String, String> {
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    val hour = cal.get(Calendar.HOUR_OF_DAY)
    val part = when {
        hour < 5 || hour >= 23 -> "night"
        hour < 12 -> "morning"
        hour < 18 -> "afternoon"
        else -> "evening"
    }
    val options = HELLOS.getValue(part)
    return options[cal.get(Calendar.DAY_OF_YEAR) % options.size]
}

internal fun clockText(now: Long): String {
    val date = Date(now)
    val weekday = android.text.format.DateFormat.format("EEEE", date)
    val day = DateFormat.getDateInstance(DateFormat.MEDIUM).format(date)
    val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(date)
    return "$weekday · $day · $time"
}

// --- Today in Chinese: weekday, lunar date and zodiac year (all computed on the device) ------

private val WEEKDAYS = arrayOf("星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六")
private val STEMS = "甲乙丙丁戊己庚辛壬癸"
private val BRANCHES = "子丑寅卯辰巳午未申酉戌亥"
private val DIGITS = arrayOf("", "一", "二", "三", "四", "五", "六", "七", "八", "九", "十")

internal fun chineseToday(now: Long, script: ChineseScript): String {
    val traditional = script == ChineseScript.TRADITIONAL
    val weekday = WEEKDAYS[Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.DAY_OF_WEEK) - 1]
    val lunar = runCatching {
        val cal = ChineseCalendar(Date(now))
        val cycleYear = cal.get(IcuCalendar.YEAR)            // 1..60 in the sexagenary cycle
        val month = cal.get(IcuCalendar.MONTH) + 1
        val day = cal.get(IcuCalendar.DAY_OF_MONTH)
        val leap = cal.get(IcuCalendar.IS_LEAP_MONTH) == 1
        val animals = if (traditional) "鼠牛虎兔龍蛇馬羊猴雞狗豬" else "鼠牛虎兔龙蛇马羊猴鸡狗猪"
        val i = (cycleYear - 1).mod(60)
        val year = "${STEMS[i % 10]}${BRANCHES[i % 12]}${animals[i % 12]}年"
        val monthName = (if (leap) (if (traditional) "閏" else "闰") else "") + lunarMonth(month, traditional)
        "$year · 农历$monthName${lunarDay(day)}".let { if (traditional) it.replace("农历", "農曆") else it }
    }.getOrNull()
    return listOfNotNull(weekday, lunar).joinToString(" · ")
}

private fun lunarMonth(month: Int, traditional: Boolean): String = when (month) {
    1 -> "正月"
    11 -> "冬月"
    12 -> if (traditional) "臘月" else "腊月"
    else -> "${DIGITS[month]}月"
}

private fun lunarDay(day: Int): String = when {
    day <= 10 -> "初${DIGITS[day]}"
    day < 20 -> "十${DIGITS[day - 10]}"
    day == 20 -> "二十"
    day < 30 -> "廿${DIGITS[day - 20]}"
    else -> "三十"
}
