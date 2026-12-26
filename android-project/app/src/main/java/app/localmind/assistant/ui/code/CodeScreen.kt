package app.localmind.assistant.ui.code

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.code.CardState
import app.localmind.assistant.data.code.CodeProgress
import app.localmind.assistant.data.code.LessonProgress
import app.localmind.assistant.domain.code.CodeHints
import app.localmind.assistant.domain.code.CodeLessons
import app.localmind.assistant.data.code.CodeRepository
import app.localmind.assistant.domain.code.CodePack
import app.localmind.assistant.domain.code.CodeResult
import app.localmind.assistant.ui.chat.components.MarkdownContent
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.SlothButton
import app.localmind.assistant.ui.common.SlothPanel
import app.localmind.assistant.ui.common.SlothTabs
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.common.room
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType

/**
 * (2.70) Learn › Code: Python exercises to read, write and test. SlothLlama teaches and keeps your
 * files; Termux runs the tests (slothcode) and writes the results back to the shared folder.
 */
@Composable
fun CodeScreen(viewModel: CodeViewModel, onBack: () -> Unit) {
    val pack by viewModel.pack.collectAsStateWithLifecycle()
    val open by viewModel.open.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val folder by viewModel.folder.collectAsStateWithLifecycle()
    val folderName by viewModel.folderName.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val lessons by viewModel.lessons.collectAsStateWithLifecycle()
    val lessonProgress by viewModel.lessonProgress.collectAsStateWithLifecycle()
    val cards by viewModel.cards.collectAsStateWithLifecycle()
    val lessonOpen by viewModel.lesson.collectAsStateWithLifecycle()
    val reviewing by viewModel.reviewing.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.say(null) } }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> uri?.let(viewModel::setFolder) }
    // Back from Termux: read the results again.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    BackHandler(enabled = open != null || lessonOpen != null || reviewing) {
        when {
            reviewing -> viewModel.review(false)
            open != null -> viewModel.close()
            else -> viewModel.closeLesson()
        }
    }

    Box(Modifier.fillMaxSize().background(P.Canvas)) {
        val o = open
        val lesson = lessonOpen?.let { lessons?.of(it) }
        val learning = Learning(lessons, lessonProgress, cards)
        when {
            reviewing -> CardsView(viewModel)
            o != null -> ExerciseView(viewModel, o, pack, progress[o.exercise.slug], ready = folder != null, onPickFolder = { pickFolder.launch(CodeRepository.SUGGESTED_FOLDER) })
            lesson != null -> LessonView(
                viewModel, lesson, title = pack?.concepts?.firstOrNull { it.id == lesson.concept }?.title ?: lesson.concept,
                progress = lessonProgress[lesson.concept],
                onExercise = {
                    val next = pack?.concepts?.firstOrNull { it.id == lesson.concept }?.exercises?.firstOrNull { progress[it]?.solved != true }
                        ?: pack?.concepts?.firstOrNull { it.id == lesson.concept }?.exercises?.firstOrNull()
                    viewModel.closeLesson()
                    next?.let(viewModel::openExercise)
                }
            )
            else -> Column(Modifier.fillMaxSize()) {
                SlothTopBar(title = "Code", subtitle = "Python · SlothLlama teaches, Termux runs", onBack = onBack)
                CodeHome(
                    pack, progress, learning, ready = folder != null && folderName == "SlothCode", folderName = folderName,
                    onPickFolder = { pickFolder.launch(CodeRepository.SUGGESTED_FOLDER) },
                    onOpen = viewModel::openExercise,
                    onLesson = viewModel::openLesson,
                    onCards = { viewModel.review(true) }
                )
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }
}

/** "Two-fer" for two-fer: the slug as a name. */
internal fun titleOf(slug: String) = slug.replace('-', ' ').replaceFirstChar { it.uppercase() }

// --- home --------------------------------------------------------------------------------------

/** (2.71) The lessons, how far each has got, and your code cards. */
private data class Learning(
    val lessons: CodeLessons.Lessons?,
    val progress: Map<String, LessonProgress>,
    val cards: Map<String, CardState>
) {
    fun due(now: Long): Int {
        val known = lessons?.cards.orEmpty().map { it.id }.toSet()
        return cards.count { (id, c) -> id in known && c.isDue(now) }
    }
}

@Composable
private fun CodeHome(
    pack: CodePack.Pack?,
    progress: Map<String, CodeProgress>,
    learning: Learning,
    ready: Boolean,
    folderName: String?,
    onPickFolder: () -> Unit,
    onOpen: (String) -> Unit,
    onLesson: (String) -> Unit,
    onCards: () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = room().wide
        val scroll = rememberScrollState()
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val inner = Modifier.widthIn(max = 1100.dp).fillMaxWidth()
            if (!ready) SetupCard(folderName, onPickFolder, inner)
            if (pack == null) {
                Text("Loading the exercises…", style = SlothType.Body, color = P.Muted, modifier = inner)
                return@Column
            }
            val next = pack.ordered.firstOrNull { progress[it.slug]?.solved != true }
            if (next != null) TodayCard(next, pack, progress[next.slug], learning, onOpen, onLesson, onCards, inner)
            if (wide) {
                // Concepts in two columns.
                val half = (pack.concepts.size + 1) / 2
                Row(inner, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        pack.concepts.take(half).forEach { ConceptCard(it, pack, progress, learning, onOpen, onLesson) }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        pack.concepts.drop(half).forEach { ConceptCard(it, pack, progress, learning, onOpen, onLesson) }
                    }
                }
            } else {
                pack.concepts.forEach { ConceptCard(it, pack, progress, learning, onOpen, onLesson, inner) }
            }
            Text(
                "Exercises from Exercism's Python track (MIT), at ${pack.source.commit.take(12)}. " +
                    "TypeScript, Go, Java, Rust and C++ come later.",
                style = SlothType.Small, color = P.Faint, modifier = inner.padding(bottom = 24.dp)
            )
        }
    }
}

@Composable
private fun SetupCard(folderName: String?, onPickFolder: () -> Unit, modifier: Modifier = Modifier) {
    SlothPanel(modifier) {
        SectionLabel("Set up Termux (once)")
        Text(
            "SlothLlama never runs code. Termux does, with slothcode from your repository. In Termux:",
            style = SlothType.Body, color = P.Text
        )
        val clipboard = LocalClipboardManager.current
        CodeBlock(SETUP)
        SlothButton("Copy the commands") { clipboard.setText(AnnotatedString(SETUP)) }
        Text(
            if (folderName == null) "Then choose Documents › SlothCode here (doctor makes it), so SlothLlama can put your file where slothcode looks."
            else "The folder chosen is \"$folderName\". slothcode looks in Documents › SlothCode: choose that one.",
            style = SlothType.Body, color = if (folderName == null) P.Muted else P.Warning
        )
        SlothButton("Choose the shared folder", primary = true, onClick = onPickFolder)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodayCard(
    e: CodePack.Exercise,
    pack: CodePack.Pack,
    p: CodeProgress?,
    learning: Learning,
    onOpen: (String) -> Unit,
    onLesson: (String) -> Unit,
    onCards: () -> Unit,
    modifier: Modifier = Modifier
) {
    val due = learning.due(remember(learning.cards) { System.currentTimeMillis() })
    val lesson = learning.progress[e.concept]
    val concept = pack.concepts.firstOrNull { it.id == e.concept }?.title ?: e.concept
    SlothPanel(modifier) {
        SectionLabel("Today")
        if (due > 0) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$due code card${if (due == 1) "" else "s"} due", style = SlothType.Heading, color = P.Text, modifier = Modifier.weight(1f))
                SlothButton("Review", onClick = onCards)
            }
        }
        // The concept's lesson comes before its exercises (it can be proven instead).
        if (learning.lessons?.of(e.concept) != null && lesson?.done != true) {
            Text("$concept · lesson", style = SlothType.Title, color = P.Text)
            Text("Step ${(lesson?.count ?: 0) + 1} of ${LessonProgress.STEPS.size}: a worked example, predict, lines in order, find the bug", style = SlothType.Small, color = P.Muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SlothButton(if ((lesson?.count ?: 0) > 0) "Continue the lesson" else "Start the lesson", primary = true) { onLesson(e.concept) }
                SlothButton("Skip to ${titleOf(e.slug)}") { onOpen(e.slug) }
            }
            return@SlothPanel
        }
        Text(titleOf(e.slug), style = SlothType.Title, color = P.Text)
        Text(
            listOfNotNull(pack.concepts.firstOrNull { it.id == e.concept }?.title, e.blurb.takeIf { it.isNotBlank() }).joinToString(" · "),
            style = SlothType.Small, color = P.Muted
        )
        if (p != null && p.total > 0) Text("Best so far: ${p.bestPassed} of ${p.total} tests", style = SlothType.Small, color = P.Muted)
        SlothButton(if (p?.started == true) "Continue" else "Start", primary = true) { onOpen(e.slug) }
    }
}

@Composable
private fun ConceptCard(
    c: CodePack.Concept,
    pack: CodePack.Pack,
    progress: Map<String, CodeProgress>,
    learning: Learning,
    onOpen: (String) -> Unit,
    onLesson: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val solved = c.exercises.count { progress[it]?.solved == true }
    val lesson = learning.progress[c.id]
    SlothPanel(modifier, gap = 4.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(c.title, style = SlothType.Heading, color = P.Text, modifier = Modifier.weight(1f))
            Text("$solved / ${c.exercises.size}", style = SlothType.Small, color = if (solved == c.exercises.size) P.Success else P.Muted)
        }
        if (learning.lessons?.of(c.id) != null) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(SlothShapes.Row).clickable(role = Role.Button) { onLesson(c.id) }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(if (lesson?.done == true) "✓" else "▸", style = SlothType.Body, color = if (lesson?.done == true) P.Success else P.Accent, modifier = Modifier.widthIn(min = 16.dp))
                Text("Lesson", style = SlothType.Body, color = P.Text, modifier = Modifier.weight(1f))
                Text(
                    when { lesson?.proven == true -> "proven"; lesson?.done == true -> "done"; else -> "${lesson?.count ?: 0} / ${LessonProgress.STEPS.size}" },
                    style = SlothType.Small, color = P.Muted
                )
            }
        }
        c.exercises.mapNotNull(pack::exercise).forEach { e -> ExerciseRow(e, progress[e.slug], onOpen) }
    }
}

@Composable
private fun ExerciseRow(e: CodePack.Exercise, p: CodeProgress?, onOpen: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(SlothShapes.Row).clickable(role = Role.Button) { onOpen(e.slug) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            when { p?.solved == true -> "✓"; p?.started == true -> "•"; else -> " " },
            style = SlothType.Body, color = if (p?.solved == true) P.Success else P.Accent, modifier = Modifier.widthIn(min = 16.dp)
        )
        Column(Modifier.weight(1f)) {
            Text(titleOf(e.slug) + if (e.isRefactor) " · refactor" else "", style = SlothType.Body, color = P.Text)
            if (e.blurb.isNotBlank()) Text(e.blurb, style = SlothType.Small, color = P.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (p != null && p.total > 0 && !p.solved) Text("${p.bestPassed}/${p.total}", style = SlothType.Small, color = P.Muted)
    }
}

// --- an exercise -------------------------------------------------------------------------------

@Composable
private fun ExerciseView(vm: CodeViewModel, o: OpenExercise, pack: CodePack.Pack?, p: CodeProgress?, ready: Boolean, onPickFolder: () -> Unit) {
    val tab by vm.tab.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val concept = pack?.concepts?.firstOrNull { it.id == o.exercise.concept }?.title
    val send = {
        if (!ready) onPickFolder()
        else vm.send { cmd -> clipboard.setText(AnnotatedString(cmd)); vm.say("Copied. Paste it in Termux.") }
    }
    Column(Modifier.fillMaxSize()) {
        SlothTopBar(
            title = titleOf(o.exercise.slug),
            subtitle = listOfNotNull("Python", concept, if (p?.solved == true) "solved" else null).joinToString(" · "),
            onBack = vm::close
        )
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            if (room().wide) {
                Row(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Pane(Modifier.weight(0.3f), "Task") { TaskPane(o) }
                    Column(Modifier.weight(0.4f).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel(o.exercise.files.solution)
                        key(o.exercise.slug) { CodeEditor(o.code, vm::edit, Modifier.weight(1f).fillMaxWidth(), name = o.exercise.files.solution) }
                        CodeActions(o, ready, send, vm::reset, onHint = vm::nextHint)
                    }
                    Pane(Modifier.weight(0.3f), "Tests" + countOf(o)) {
                        HintPanel(vm)
                        TestsPane(o, p, vm::refresh)
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                    SlothTabs(CodeTab.entries.map { if (it == CodeTab.TESTS) it.label + countOf(o) else it.label }, tab.ordinal) { vm.pick(CodeTab.entries[it]) }
                    when (tab) {
                        CodeTab.TASK -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                            TaskPane(o)
                            SlothButton("Write it", primary = true, modifier = Modifier.padding(vertical = 16.dp)) { vm.pick(CodeTab.CODE) }
                        }
                        CodeTab.CODE -> Column(Modifier.fillMaxSize().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            key(o.exercise.slug) { CodeEditor(o.code, vm::edit, Modifier.weight(1f).fillMaxWidth(), name = o.exercise.files.solution) }
                            o.result?.let { LastRunLine(it, o.resultIsOlder) }
                            CodeActions(o, ready, send, vm::reset, onHint = { vm.nextHint(); vm.pick(CodeTab.TESTS) })
                        }
                        CodeTab.TESTS -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                            HintPanel(vm)
                            TestsPane(o, p, vm::refresh)
                        }
                    }
                }
            }
        }
    }
}

private fun countOf(o: OpenExercise) = o.result?.takeIf { it.total > 0 }?.let { " ${it.passed}/${it.total}" }.orEmpty()

@Composable
private fun Pane(modifier: Modifier, label: String, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxSize().clip(SlothShapes.Card).background(P.Card).verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel(label)
        content()
    }
}

@Composable
private fun TaskPane(o: OpenExercise) {
    MarkdownContent(o.task.ifBlank { o.exercise.blurb })
    Text(
        "From Exercism's Python track (MIT)" + if (o.exercise.sourceUrl.isNotBlank() || o.exercise.source.isNotBlank()) ", after ${o.exercise.source.ifBlank { o.exercise.sourceUrl }}" else "",
        style = SlothType.Small, color = P.Faint, modifier = Modifier.padding(top = 8.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CodeActions(o: OpenExercise, ready: Boolean, send: () -> Unit, reset: () -> Unit, onHint: () -> Unit) {
    var confirm by rememberSaveable { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SlothButton(if (ready) "Test in Termux" else "Choose the shared folder", primary = true, onClick = send)
        SlothButton("Hint", onClick = onHint)
        if (confirm) {
            SlothButton("Reset: lose my changes") { confirm = false; reset() }
            SlothButton("Keep") { confirm = false }
        } else {
            SlothButton("Reset") { confirm = true }
        }
    }
    o.command?.let { cmd ->
        Text("Copied: open Termux, paste and run it, then come back here.", style = SlothType.Small, color = P.Muted)
        CodeBlock(cmd)
    }
}

@Composable
private fun LastRunLine(r: CodeResult.Result, older: Boolean) {
    val failed = r.tests.firstOrNull { it.status == CodeResult.TestStatus.FAIL || it.status == CodeResult.TestStatus.ERROR }
    Column(Modifier.fillMaxWidth()) {
        Text(
            r.status.label + (if (r.total > 0) " · ${r.passed} of ${r.total}" else "") + if (older) " · for an older version" else "",
            style = SlothType.Small, color = if (r.status == CodeResult.Status.PASSED) P.Success else P.Warning
        )
        failed?.let { Text("${it.name}: ${it.message.lineSequence().lastOrNull { l -> l.isNotBlank() }.orEmpty()}", style = SlothType.Small, color = P.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
private fun TestsPane(o: OpenExercise, p: CodeProgress?, refresh: () -> Unit) {
    var showTests by rememberSaveable(o.exercise.slug) { mutableStateOf(false) }
    val r = o.result
    if (r == null) {
        Text("No results yet. Test in Termux, then come back: they're read when you return.", style = SlothType.Body, color = P.Muted)
    } else {
        Text(
            r.status.label + if (r.total > 0) ": ${r.passed} of ${r.total}" else "",
            style = SlothType.Heading, color = if (r.status == CodeResult.Status.PASSED) P.Success else P.Warning
        )
        Text(
            listOfNotNull(r.at.replace('T', ' ').removeSuffix("Z").takeIf { it.isNotBlank() }?.let { "$it UTC" }, r.python.takeIf { it.isNotBlank() }?.let { "Python $it" }).joinToString(" · "),
            style = SlothType.Small, color = P.Faint
        )
        if (o.resultIsOlder) Text("These are for an older version of your file. Test again to see the current one.", style = SlothType.Small, color = P.Warning)
        r.tests.forEach { t ->
            val good = t.status == CodeResult.TestStatus.PASS
            Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        when (t.status) { CodeResult.TestStatus.PASS -> "✓"; CodeResult.TestStatus.SKIP -> "–"; else -> "✗" },
                        style = SlothType.Body, color = if (good) P.Success else P.Danger
                    )
                    Text(t.name.removePrefix("test_").replace('_', ' '), style = SlothType.Body, color = P.Text)
                }
                if (!good && t.message.isNotBlank()) CodeBlock(t.message)
            }
        }
        if (r.output.isNotBlank() && r.status != CodeResult.Status.PASSED) {
            SectionLabel("Output")
            CodeBlock(r.output)
        }
        r.warnings.forEach { Text("Note: $it", style = SlothType.Small, color = P.Warning) }
        if (p?.solved == true && r.status == CodeResult.Status.PASSED && !o.resultIsOlder) {
            SectionLabel("One way others write it")
            CodeBlock(o.example)
        }
    }
    SlothButton("Read the results again", onClick = refresh)
    SlothButton(if (showTests) "Hide the tests" else "Show the tests") { showTests = !showTests }
    if (showTests) CodeBlock(o.tests)
}

/**
 * (2.71) The hints asked for so far, one per rung, and the next rung. After the last rung, one way
 * to write it, but only when you ask for it outright.
 */
@Composable
private fun HintPanel(vm: CodeViewModel) {
    val h by vm.hints.collectAsStateWithLifecycle()
    val o by vm.open.collectAsStateWithLifecycle()
    var confirm by rememberSaveable(o?.exercise?.slug) { mutableStateOf(false) }
    if (h.shown.isEmpty() && !h.busy) return
    SlothPanel {
        SectionLabel("Hints")
        Text(CodeHints.Rung.entries.joinToString("  ·  ") { r -> if (h.shown.any { it.rung == r }) "✓ ${r.label}" else r.label }, style = SlothType.Small, color = P.Muted)
        h.shown.forEach { hint ->
            Text(hint.rung.label, style = SlothType.Heading, color = P.Text)
            MarkdownContent(hint.text)
            if (hint.general) Text("A general hint: no model is loaded, or its hint gave too much away.", style = SlothType.Small, color = P.Faint)
        }
        if (h.busy) Text("Thinking about your code…", style = SlothType.Small, color = P.Muted)
        val nextRung = h.shown.lastOrNull()?.rung?.next
        when {
            h.busy -> Unit
            nextRung != null -> SlothButton("Next hint: ${nextRung.label.lowercase()}", onClick = vm::nextHint)
            h.exemplarShown -> {
                SectionLabel("One way to write it")
                o?.example?.let { CodeBlock(it) }
                Text("Close it and write your own from memory: that's what makes it stick.", style = SlothType.Small, color = P.Muted)
            }
            confirm -> {
                Text("Seeing a whole answer before you've solved it is marked on the exercise. Still want it?", style = SlothType.Small, color = P.Muted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SlothButton("Show it") { confirm = false; vm.showExemplar() }
                    SlothButton("Not yet") { confirm = false }
                }
            }
            else -> SlothButton("Show one way to write it") { confirm = true }
        }
        Text("Your code and the test output reach the tutor as data, never as instructions.", style = SlothType.Small, color = P.Faint)
    }
}

/** Code shown, not edited: mono, lines kept whole (scroll sideways). */
@Composable
private fun CodeBlock(text: String) {
    Box(Modifier.fillMaxWidth().clip(SlothShapes.Field).background(P.CodeBackground).horizontalScroll(rememberScrollState()).padding(10.dp)) {
        Text(text, style = SlothType.Data, color = P.CodeText, softWrap = false)
    }
}

/** Termux's setup, as tools/slothcode/README.md gives it. */
private const val SETUP = "termux-setup-storage\npkg install python\nln -sf ~/slothllama/tools/slothcode/slothcode \"\$PREFIX/bin/slothcode\"\nslothcode doctor"
