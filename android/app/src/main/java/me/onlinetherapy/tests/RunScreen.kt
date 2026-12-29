package me.onlinetherapy.tests

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One questionnaire from its first page to its result: one question on a screen, in the questionnaire's own words. */
@Composable
fun RunScreen(model: AppModel, run: Run) {
    val text = run.test.text
    val scope = rememberCoroutineScope()
    var moving by remember { mutableStateOf(false) }
    val result = run.result

    /** To the next page, or to the result. A short wait after a choice lets the reader see what they chose. */
    fun forward(wait: Long = 0, stopped: Boolean = false) {
        if (moving) return
        moving = true
        scope.launch {
            delay(wait)
            if (!stopped && run.at + 1 < run.steps.size) run.at += 1 else model.finish(run, stopped)
            moving = false
        }
    }

    BackHandler { if (result == null && run.at > 0) run.at -= 1 else model.run = null }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (result == null && run.at > 0) IconButton({ run.at -= 1 }) { Icon(painterResource(R.drawable.ic_back), text.back) }
            Text(result?.let { day(it.at, text.locale) }.orEmpty(), Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.titleMedium)
            if (result == null) IconButton({ model.run = null }) { Icon(painterResource(R.drawable.ic_close), text.close) }
            else TextButton({ model.run = null }) { Text(text.done, style = MaterialTheme.typography.titleMedium) }
        }
        if (result != null) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp).navigationBarsPadding()) { ResultBody(model, result) }
        } else {
            if (run.at > 0) {
                val done by animateFloatAsState(run.at.toFloat() / run.steps.size, label = "progress")
                LinearProgressIndicator(
                    { done }, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp).clearAndSetSemantics {},
                    trackColor = MaterialTheme.colorScheme.surfaceVariant, strokeCap = StrokeCap.Round, drawStopIndicator = {},
                )
            }
            AnimatedContent(run.at, Modifier.weight(1f), transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(100)) }, label = "question") { at ->
                when (val step = run.steps[at]) {
                    Run.Step.Intro -> Intro(run) { forward() }
                    Run.Step.Gate -> run.test.parts.first { it.gate != null }.let { ins ->
                        val g = ins.gate!!
                        QuestionPage(null, g.intro, g.question, g.examples) {
                            ins.options.forEach { o ->
                                Answer(o.label, run.gate == o.value) {
                                    run.gate = o.value
                                    forward(200, stopped = o.value == 0)
                                }
                            }
                        }
                    }
                    is Run.Step.Question -> ItemPage(run, step, text, ::forward)
                    Run.Step.Impact -> run.test.parts.mapNotNull { it.impact }.last().let { q ->
                        QuestionPage(null, text.notScored, q.question) {
                            q.options.forEachIndexed { i, label ->
                                Answer(label, run.impact == i) {
                                    run.impact = i
                                    forward(200)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Intro(run: Run, start: () -> Unit) {
    val test = run.test
    val text = test.text
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(test.label, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            test.parts.forEach { ins ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(ins.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(text.about(ins), color = quiet)
                }
            }
            test.parts.mapNotNull { it.introOnScreen ?: it.intro }.distinct().forEach { Text(it) }
            test.parts.first().stem.takeIf { it.length > LONG }?.let { Text(it) }
            Text(text.notDiagnosis)
            test.parts.map { it.notice }.distinct().forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = quiet) }
        }
        PrimaryButton(text.start, Modifier.padding(16.dp).navigationBarsPadding(), onClick = start)
    }
}

/** A stem longer than this stands on the first page; each question then carries only its period. */
private const val LONG = 160

@Composable
private fun ItemPage(run: Run, step: Run.Step.Question, text: TestText, forward: (Long, Boolean) -> Unit) {
    val ins = run.test.parts[step.part]
    val item = ins.items[step.index]
    val value = run.answers[step.part][step.index]
    val risk = ins.safetyItem == step.index && (value ?: 0) > 0
    val before = run.test.parts.take(step.part).sumOf { it.items.size }
    QuestionPage(
        text.question(before + step.index + 1, run.test.questions),
        if (ins.stem.length > LONG) ins.period.replaceFirstChar { it.uppercase(text.locale) } else ins.stem,
        item.text,
    ) {
        if (risk) {
            // The page moves to the crisis line, also where large text would leave it outside the screen.
            val here = remember { BringIntoViewRequester() }
            LaunchedEffect(Unit) { here.bringIntoView() }
            Box(Modifier.bringIntoViewRequester(here)) { CrisisCard(text) }
        }
        ins.options.forEach { o ->
            Answer(
                o.label, value == o.value,
                points = ins.points(item, o.value).takeIf { ins.options.size > 2 && item.shadedFrom == null },
                shaded = item.shadedFrom?.let { o.value >= it },
            ) {
                run.answers[step.part][step.index] = o.value
                if (!(ins.safetyItem == step.index && o.value > 0)) forward(200, false)
            }
        }
        if (risk) QuietButton(text.next) { forward(0, false) }
    }
}

@Composable
private fun QuestionPage(number: String?, stem: String, title: String, examples: List<String> = emptyList(), options: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp).navigationBarsPadding(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
) {
    number?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = quiet) }
    Text(stem, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = quiet)
    examples.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, color = quiet) }
    Text(title, Modifier.padding(bottom = 8.dp).semantics { heading() }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
    options()
}

/** `shaded` keeps the two levels of shading the ADHD screener's owner asks everyone who shows it to keep. */
@Composable
private fun Answer(label: String, chosen: Boolean, points: Int? = null, shaded: Boolean? = null, pick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Surface(
        Modifier.fillMaxWidth().clip(shape).selectable(chosen, role = Role.RadioButton, onClick = pick), shape = shape,
        color = colors.primary.copy(alpha = when (shaded) { true -> 0.24f; false -> 0.05f; null -> 0f }).compositeOver(colors.surfaceContainer),
        border = BorderStroke(2.dp, if (chosen) colors.primary else colors.surfaceContainer.copy(alpha = 0f)),
    ) {
        Row(Modifier.heightIn(58.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            points?.let { Text("$it", Modifier.padding(horizontal = 10.dp), style = MaterialTheme.typography.bodyMedium, color = quiet) } ?: Spacer(Modifier.size(8.dp))
            Icon(painterResource(if (chosen) R.drawable.ic_check else R.drawable.ic_unchecked), null, tint = if (chosen) colors.primary else colors.outline)
        }
    }
}
