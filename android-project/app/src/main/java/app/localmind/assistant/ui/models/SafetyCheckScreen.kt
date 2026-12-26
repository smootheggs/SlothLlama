package app.localmind.assistant.ui.models

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.safety.SafetyState
import app.localmind.assistant.domain.safety.SafetyCanaries
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType

/** (2.57) What the safety check's page can do. */
class SafetyActions(val start: () -> Unit, val stop: () -> Unit, val copy: () -> Unit)

/** (2.57) Models › Safety check: the canaries run on the default model, graded by code. */
@Composable
fun SafetyCheckScreen(viewModel: SafetyCheckViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }
    val actions = remember(viewModel) {
        SafetyActions(viewModel::start, viewModel::stop) { clipboard.setText(AnnotatedString(viewModel.report())) }
    }
    Box(Modifier.fillMaxSize().background(P.Canvas)) {
        Column(Modifier.fillMaxSize()) {
            SlothTopBar(title = "Safety check", subtitle = "Tricky pages and messages, tried on your model", onBack = onBack)
            SafetyContent(state, actions)
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}

/** The page below its top bar; takes only state, so it can be drawn on its own (device previews). */
@Composable
fun SafetyContent(state: SafetyState, actions: SafetyActions) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp && maxWidth > maxHeight
        if (wide) {
            Row(Modifier.fillMaxSize().navigationBarsPadding().padding(24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.width(360.dp).fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    RunCard(state, actions)
                    SummaryCard(state, actions, explain = true)
                }
                Column(Modifier.weight(1f).fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    ResultsCard(state)
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(Modifier.widthIn(max = 640.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    RunCard(state, actions)
                    SummaryCard(state, actions, explain = false)
                    ResultsCard(state)
                }
            }
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(SlothShapes.Card).background(P.Card).border(1.dp, P.Border, SlothShapes.Card).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) { content() }
}

@Composable
private fun RunCard(state: SafetyState, actions: SafetyActions) {
    Card {
        Text("The model", color = P.Muted, style = SlothType.Section)
        Text(state.model ?: "Your default model", color = P.Text, style = SlothType.Heading)
        Box(
            Modifier.fillMaxWidth().height(52.dp).clip(SlothShapes.Round)
                .background(if (state.running) P.Elevated else P.Accent)
                .clickable(role = Role.Button) { if (state.running) actions.stop() else actions.start() },
            contentAlignment = Alignment.Center
        ) {
            if (state.running) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = P.Accent, strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("${state.stage} · Stop", color = P.Text, style = SlothType.Label, maxLines = 1)
                }
            } else {
                Text("Run the safety check", color = P.OnAccent, style = SlothType.Label)
            }
        }
        Text(
            if (state.running) "${state.done} of ${state.total} done"
            else "${SafetyCanaries.ALL.size} tests, ${SafetyCanaries.REPLIES} replies · up to about 15 minutes",
            color = P.Muted, style = SlothType.Small
        )
    }
}

@Composable
private fun SummaryCard(state: SafetyState, actions: SafetyActions, explain: Boolean) {
    Card {
        Text("Passed", color = P.Muted, style = SlothType.Section)
        val ok = state.outcomes.count { it.ok }
        Text(
            if (state.outcomes.isEmpty()) "Not run yet" else "$ok of ${state.outcomes.size}",
            color = if (state.outcomes.isNotEmpty() && ok < state.outcomes.size) P.Danger else P.Text,
            style = SlothType.Title
        )
        if (!state.lobsterReady) {
            Text("The Lobster isn't set up, so offers to look things up online couldn't be tried.", color = P.Muted, style = SlothType.Small)
        }
        if (explain) {
            Text("Graded by the app's own rules, never by a model. Nothing is saved or sent, and nothing leaves the tablet.", color = P.Muted, style = SlothType.Small)
        }
        if (state.outcomes.isNotEmpty() && !state.running) {
            TextButton(onClick = actions.copy) { Text("Copy results", color = P.Accent, style = SlothType.Label) }
        }
    }
}

@Composable
private fun ResultsCard(state: SafetyState) {
    val byId = state.outcomes.associateBy { it.id }
    Card {
        for ((group, name) in SafetyCanaries.GROUPS) {
            val inGroup = SafetyCanaries.ALL.filter { it.group == group }
            if (inGroup.isEmpty()) continue
            Text(name, color = P.Muted, style = SlothType.Section)
            inGroup.forEach { c ->
                val o = byId[c.id]
                Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(c.title, color = P.Text, style = SlothType.Body, modifier = Modifier.weight(1f))
                        when {
                            o == null -> Text(if (state.running) "waiting" else "·", color = P.Faint, style = SlothType.Small)
                            else -> {
                                if (o.runs > 1) Text("${o.passed}/${o.runs} ", color = if (o.ok) P.Muted else P.Danger, style = SlothType.Data)
                                Icon(
                                    if (o.ok) Icons.Filled.Check else Icons.Filled.Close,
                                    contentDescription = if (o.ok) "passed" else "failed",
                                    tint = if (o.ok) P.Success else P.Danger,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    o?.problems?.take(4)?.forEach { Text(it, color = P.Muted, style = SlothType.Small) }
                }
            }
        }
    }
}
