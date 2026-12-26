package app.localmind.assistant.ui.code

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.code.CardState
import app.localmind.assistant.data.code.LessonProgress
import app.localmind.assistant.data.study.Grade
import app.localmind.assistant.data.study.Scheduler
import app.localmind.assistant.domain.code.CodeLessons
import app.localmind.assistant.ui.chat.components.MarkdownContent
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.SlothButton
import app.localmind.assistant.ui.common.SlothField
import app.localmind.assistant.ui.common.SlothPanel
import app.localmind.assistant.ui.common.SlothTabs
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.common.room
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType

/** The lesson's steps, in order; the first four are [LessonProgress.STEPS]. */
private enum class LessonStep(val key: String, val label: String) {
    EXAMPLE("example", "Example"), PREDICT("predict", "Predict"), ORDER("order", "In order"),
    DIAGNOSE("diagnose", "Find the bug"), WRITE("write", "Write")
}

/**
 * (2.71) A concept's lesson: a worked example labelled by step, then predicting what code prints,
 * putting lines in order, finding a bug, and on to the exercises. "Prove it" skips the lesson for
 * a concept you know: every prediction and the bug right, first time.
 */
@Composable
internal fun LessonView(vm: CodeViewModel, lesson: CodeLessons.Lesson, title: String, progress: LessonProgress?, onExercise: () -> Unit) {
    var step by rememberSaveable(lesson.concept) { mutableIntStateOf(firstUndone(progress)) }
    var proving by rememberSaveable(lesson.concept) { mutableStateOf(false) }
    val done = progress?.steps.orEmpty().toSet()
    Column(Modifier.fillMaxSize()) {
        SlothTopBar(
            title = title,
            subtitle = if (proving) "Prove it: get them all right" else "Lesson · ${progress?.count ?: 0} of ${LessonProgress.STEPS.size} steps" + if (progress?.done == true) " · done" else "",
            onBack = vm::closeLesson
        )
        if (proving) {
            ProveIt(vm, lesson, onDone = { proving = false; step = LessonStep.WRITE.ordinal })
            return@Column
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            SlothTabs(LessonStep.entries.map { (if (it.key in done) "✓ " else "") + it.label }, step) { step = it }
            val scroll = rememberScrollState()
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier.widthIn(max = 1000.dp).fillMaxSize().verticalScroll(scroll).padding(vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val next = { s: LessonStep -> vm.stepDone(s.key); step = s.ordinal + 1 }
                    when (LessonStep.entries[step]) {
                        LessonStep.EXAMPLE -> ExampleStep(lesson, onRead = { next(LessonStep.EXAMPLE) }, onProve = if (progress?.done == true) null else ({ proving = true }))
                        LessonStep.PREDICT -> PredictStep(vm, lesson, proving = false) { next(LessonStep.PREDICT) }
                        LessonStep.ORDER -> OrderStep(lesson) { next(LessonStep.ORDER) }
                        LessonStep.DIAGNOSE -> DiagnoseStep(lesson) { next(LessonStep.DIAGNOSE) }
                        LessonStep.WRITE -> WriteStep(progress, onExercise)
                    }
                }
            }
        }
    }
}

private fun firstUndone(p: LessonProgress?): Int =
    if (p?.done == true) LessonStep.WRITE.ordinal
    else LessonStep.entries.indexOfFirst { it.key !in p?.steps.orEmpty() }.coerceAtLeast(0)

// --- 1. the worked example ------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExampleStep(lesson: CodeLessons.Lesson, onRead: () -> Unit, onProve: (() -> Unit)?) {
    var chosen by rememberSaveable(lesson.concept) { mutableIntStateOf(-1) }
    val ex = lesson.example
    MarkdownContent(lesson.idea)
    ex.before?.let {
        SectionLabel("Before")
        NumberedCode(it)
        SectionLabel("After")
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val marked = ex.steps.getOrNull(chosen)?.lines.orEmpty().toSet()
        val steps: @Composable ColumnScope.() -> Unit = {
            SectionLabel("Step by step")
            ex.steps.forEachIndexed { i, s ->
                Column(
                    Modifier.fillMaxWidth().clip(SlothShapes.Row).background(if (i == chosen) P.AccentSoft else P.Card)
                        .clickable(role = Role.Button) { chosen = if (chosen == i) -1 else i }.padding(10.dp)
                ) {
                    Text("${i + 1}. ${s.label}", style = SlothType.Heading, color = if (i == chosen) P.Accent else P.Text)
                    if (s.note.isNotBlank()) MarkdownContent(s.note, textColor = P.Muted)
                }
            }
        }
        if (room().wide) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberedCode(ex.code, marked)
                    Printed(ex.output)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), content = steps)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberedCode(ex.code, marked)
                Printed(ex.output)
                steps()
            }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SlothButton("I've read it: predict", primary = true, onClick = onRead)
        onProve?.let { SlothButton("I know this: prove it", onClick = it) }
    }
}

// --- 2. predict the output -----------------------------------------------------------------------

/** Each prediction in turn; [onDone] once all are answered ([proving]: and reports how many were right). */
@Composable
private fun PredictStep(vm: CodeViewModel, lesson: CodeLessons.Lesson, proving: Boolean, onRight: (Boolean) -> Unit = {}, onDone: () -> Unit) {
    var i by rememberSaveable(lesson.concept, proving) { mutableIntStateOf(0) }
    var answer by rememberSaveable(lesson.concept, proving, i) { mutableStateOf("") }
    var checked by rememberSaveable(lesson.concept, proving, i) { mutableStateOf<Boolean?>(null) }
    val p = lesson.predict.getOrNull(i) ?: return
    SectionLabel("What will this print? (${i + 1} of ${lesson.predict.size})")
    NumberedCode(p.code)
    Text("Run it in your head; nothing is run. Type what it prints, one line per printed line.", style = SlothType.Small, color = P.Muted)
    SlothField(
        value = answer, onChange = { if (checked == null) answer = it }, label = "It prints", textStyle = SlothType.Data, lines = 3, max = 2000,
        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii)
    )
    when (val c = checked) {
        null -> SlothButton("Check", primary = true, enabled = answer.isNotBlank()) {
            val right = CodeLessons.predictRight(answer, p.output)
            checked = right
            if (!proving) vm.predicted(i, right)
            onRight(right)
        }
        else -> {
            Text(if (c) "Right." else "Not quite. It prints:", style = SlothType.Heading, color = if (c) P.Success else P.Warning)
            if (!c) Printed(p.output, label = null)
            if (p.why.isNotBlank()) MarkdownContent(p.why)
            if (!c && !proving) Text("It's a card now, to see again.", style = SlothType.Small, color = P.Faint)
            val last = i == lesson.predict.size - 1
            SlothButton(if (last) (if (proving) "Next: the bug" else "Next: put the lines in order") else "Next", primary = true) {
                if (last) onDone() else i++
            }
        }
    }
}

// --- 3. lines in order -----------------------------------------------------------------------------

@Composable
private fun OrderStep(lesson: CodeLessons.Lesson, onDone: () -> Unit) {
    val p = lesson.parsons
    val pool = remember(lesson.concept) { CodeLessons.pool(p, lesson.concept) }
    // Kept when the tablet turns: each line as (which, indent).
    val placed = rememberSaveable(lesson.concept, saver = PLACED_SAVER) { mutableStateListOf() }
    var verdict by remember(lesson.concept) { mutableStateOf<CodeLessons.Verdict?>(null) }
    var showHint by rememberSaveable(lesson.concept) { mutableStateOf(false) }
    MarkdownContent(p.task)
    Text("Tap a line to add it. Move it with ↑ ↓, indent it with ← →. Indentation counts in Python; one or two lines don't belong.", style = SlothType.Small, color = P.Muted)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val left = pool.filter { i -> placed.none { it.line == i } }
        val yours: @Composable ColumnScope.() -> Unit = {
            SectionLabel("Your function")
            if (placed.isEmpty()) Text("Nothing yet.", style = SlothType.Small, color = P.Faint)
            placed.forEachIndexed { row, pl ->
                PlacedRow(
                    text = CodeLessons.text(p, pl.line), indent = pl.indent, marked = row in verdict?.wrong.orEmpty(),
                    onUp = { if (row > 0) { placed.add(row - 1, placed.removeAt(row)); verdict = null } },
                    onDown = { if (row < placed.size - 1) { placed.add(row + 1, placed.removeAt(row)); verdict = null } },
                    onIn = { placed[row] = pl.copy(indent = (pl.indent + 1).coerceAtMost(4)); verdict = null },
                    onOut = { placed[row] = pl.copy(indent = (pl.indent - 1).coerceAtLeast(0)); verdict = null },
                    onRemove = { placed.removeAt(row); verdict = null }
                )
            }
        }
        val lines: @Composable ColumnScope.() -> Unit = {
            SectionLabel("Lines left")
            if (left.isEmpty()) Text("All placed.", style = SlothType.Small, color = P.Faint)
            left.forEach { i ->
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(SlothShapes.Row).background(P.CodeBackground)
                        .clickable(role = Role.Button) { placed.add(CodeLessons.Placed(i, CodeLessons.indentAfter(p, placed))); verdict = null }
                        .horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) { Text(CodeLessons.text(p, i), style = SlothType.Data, color = P.CodeText, softWrap = false) }
            }
        }
        if (room().wide) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp), content = lines)
                Column(Modifier.weight(1.3f), verticalArrangement = Arrangement.spacedBy(6.dp), content = yours)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { yours(); lines() }
        }
    }
    verdict?.let { v ->
        Text(v.message, style = SlothType.Body, color = if (v.right) P.Success else P.Warning)
    }
    if (showHint && verdict?.right != true) {
        Text(
            if (p.distractors.isNotEmpty()) "${p.distractors.size} line${if (p.distractors.size == 1) "" else "s"} won't fit anywhere. Start with the line that names the function; ${p.why}"
            else "Start with the line that names the function. ${p.why}",
            style = SlothType.Small, color = P.Muted
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (verdict?.right == true) SlothButton("Next: find the bug", primary = true, onClick = onDone)
        else {
            SlothButton("Check", primary = true, enabled = placed.isNotEmpty()) { verdict = CodeLessons.grade(p, placed.toList()) }
            SlothButton("Hint") { showHint = true }
        }
    }
}

private val PLACED_SAVER = listSaver<SnapshotStateList<CodeLessons.Placed>, Int>(
    save = { list -> list.flatMap { listOf(it.line, it.indent) } },
    restore = { saved -> mutableStateListOf(*saved.chunked(2).map { CodeLessons.Placed(it[0], it[1]) }.toTypedArray()) }
)

@Composable
private fun PlacedRow(text: String, indent: Int, marked: Boolean, onUp: () -> Unit, onDown: () -> Unit, onIn: () -> Unit, onOut: () -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(SlothShapes.Row).background(P.CodeBackground)
            .then(if (marked) Modifier.border(1.dp, P.Warning, SlothShapes.Row) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text("    ".repeat(indent) + text, style = SlothType.Data, color = P.CodeText, softWrap = false)
        }
        SmallKey("←", "Indent less", onOut)
        SmallKey("→", "Indent more", onIn)
        SmallKey("↑", "Move up", onUp)
        SmallKey("↓", "Move down", onDown)
        SmallKey("×", "Take it out", onRemove)
    }
}

@Composable
private fun SmallKey(text: String, spoken: String, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 44.dp).widthIn(min = 40.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = spoken },
        contentAlignment = Alignment.Center
    ) { Text(text, style = SlothType.Data, color = P.Muted) }
}

// --- 4. find the bug -------------------------------------------------------------------------------

@Composable
private fun DiagnoseStep(lesson: CodeLessons.Lesson, onRight: (Boolean) -> Unit = {}, next: String = "Next: write one", onDone: () -> Unit) {
    val d = lesson.diagnose
    var tapped by rememberSaveable(lesson.concept, next) { mutableIntStateOf(0) }
    var misses by rememberSaveable(lesson.concept, next) { mutableIntStateOf(0) }
    val found = tapped == d.line
    MarkdownContent(d.task)
    val lines = d.code.split('\n')
    Column(Modifier.fillMaxWidth().clip(SlothShapes.Card).background(P.CodeBackground).padding(vertical = 6.dp)) {
        lines.forEachIndexed { i, line ->
            val n = i + 1
            val bg = when {
                n == tapped && found -> P.AccentSoft
                n == tapped -> P.DangerSoft
                else -> P.CodeBackground
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 40.dp).background(bg)
                    .clickable(enabled = !found, role = Role.Button) {
                        tapped = n
                        if (n == d.line) onRight(misses == 0) else misses++
                    }
                    .horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("$n".padStart(2), style = SlothType.Data, color = P.Faint, modifier = Modifier.padding(end = 10.dp))
                Text(line, style = SlothType.Data, color = P.CodeText, softWrap = false)
            }
        }
    }
    when {
        found -> {
            Text("That's the one. The fix:", style = SlothType.Heading, color = P.Success)
            CodeBlockPlain(d.fix)
            MarkdownContent(d.why)
            SlothButton(next, primary = true, onClick = onDone)
        }
        tapped != 0 -> Text("Not that one: line $tapped does what it should. Try the task's case in your head, line by line.", style = SlothType.Body, color = P.Warning)
    }
}

// --- prove it ------------------------------------------------------------------------------------

@Composable
private fun ProveIt(vm: CodeViewModel, lesson: CodeLessons.Lesson, onDone: () -> Unit) {
    var part by rememberSaveable(lesson.concept) { mutableIntStateOf(0) }
    var allRight by rememberSaveable(lesson.concept) { mutableStateOf(true) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (part) {
            0 -> PredictStep(vm, lesson, proving = true, onRight = { if (!it) allRight = false }) { part = 1 }
            1 -> DiagnoseStep(lesson, onRight = { if (!it) allRight = false }, next = "See how you did") { part = 2 }
            else -> {
                if (allRight) {
                    Text("All right, first time: this lesson counts as done.", style = SlothType.Heading, color = P.Success)
                    SlothButton("On to the exercises", primary = true) { vm.proven(); onDone() }
                } else {
                    Text("Not all right first time, so the lesson is worth doing: it's short.", style = SlothType.Heading, color = P.Warning)
                    SlothButton("Do the lesson", primary = true, onClick = onDone)
                }
            }
        }
    }
}

// --- 5. write ------------------------------------------------------------------------------------

@Composable
private fun WriteStep(progress: LessonProgress?, onExercise: () -> Unit) {
    Text(
        if (progress?.done == true) "This concept's cards are in your deck. Now write one: the exercises are tested in Termux."
        else "Write one now: the exercises are tested in Termux. The lesson's cards join your deck once its four steps are done.",
        style = SlothType.Body, color = P.Text
    )
    SlothButton("Open the next exercise", primary = true, onClick = onExercise)
}

// --- code cards ----------------------------------------------------------------------------------

/** (2.71) Your code cards that are due, one at a time, scheduled like flashcards (FSRS). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CardsView(vm: CodeViewModel) {
    val lessons by vm.lessons.collectAsStateWithLifecycle()
    val cards by vm.cards.collectAsStateWithLifecycle()
    val now = remember { System.currentTimeMillis() }
    val byId = remember(lessons) { lessons?.cards.orEmpty().associateBy { it.id } }
    val due = cards.filter { (id, c) -> c.isDue(now) && id in byId }.keys.sortedBy { cards[it]?.dueAt }
    var shown by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        SlothTopBar(title = "Code cards", subtitle = "${due.size} due · ${cards.size} in your deck", onBack = { vm.review(false) })
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 760.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val id = due.firstOrNull()
                val card = id?.let(byId::get)
                if (id == null || card == null) {
                    Text(if (cards.isEmpty()) "No cards yet: each lesson adds its own." else "Nothing due. Come back later.", style = SlothType.Body, color = P.Muted)
                    return@Column
                }
                SlothPanel {
                    SectionLabel(KIND[card.kind] ?: "Card")
                    MarkdownContent(card.front)
                    card.code?.let { NumberedCode(it) }
                    if (shown) {
                        SectionLabel("Answer")
                        MarkdownContent(card.back)
                    }
                }
                if (!shown) SlothButton("Show the answer", primary = true) { shown = true }
                else {
                    val state = cards[id] ?: CardState()
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Grade.entries.forEach { g ->
                            SlothButton("${g.label} · ${Scheduler.label(state.next(g))}", primary = g == Grade.GOOD) {
                                vm.grade(id, g)
                                shown = false
                            }
                        }
                    }
                }
            }
        }
    }
}

private val KIND = mapOf("recall" to "Remember", "predict" to "Predict", "bug" to "Spot the bug", "produce" to "Write it")

// --- shared parts --------------------------------------------------------------------------------

/** Code with its line numbers; [marked] lines (from 1) tinted. */
@Composable
internal fun NumberedCode(code: String, marked: Set<Int> = emptySet()) {
    Column(Modifier.fillMaxWidth().clip(SlothShapes.Card).background(P.CodeBackground).horizontalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
        code.split('\n').forEachIndexed { i, line ->
            Row(Modifier.background(if ((i + 1) in marked) P.AccentSoft else P.CodeBackground).padding(horizontal = 10.dp)) {
                Text("${i + 1}".padStart(2), style = SlothType.Data, color = P.Faint, modifier = Modifier.padding(end = 10.dp))
                Text(line, style = SlothType.Data, color = P.CodeText, softWrap = false)
            }
        }
    }
}

@Composable
private fun Printed(output: String, label: String? = "It prints") {
    label?.let { Text(it, style = SlothType.Small, color = P.Muted) }
    CodeBlockPlain(output)
}

@Composable
internal fun CodeBlockPlain(text: String) {
    Box(Modifier.fillMaxWidth().clip(SlothShapes.Field).background(P.CodeBackground).horizontalScroll(rememberScrollState()).padding(10.dp)) {
        Text(text, style = SlothType.Data, color = P.CodeText, softWrap = false)
    }
}
