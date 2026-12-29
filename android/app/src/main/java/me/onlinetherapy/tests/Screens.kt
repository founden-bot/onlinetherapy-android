package me.onlinetherapy.tests

import android.app.Activity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.android.play.core.review.ReviewManagerFactory
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

// ---- Tests

@Composable
fun TestsScreen(model: AppModel) = Page("Tests") {
    val catalog = Catalog.shared
    catalog.test(catalog.featured)?.let { test ->
        item(test.slug) {
            Block {
                Text("PHQ-9 and GAD-7", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(test.blurb, color = quiet)
                model.results.firstOrNull { it.slug == test.slug }?.let { Text("Last taken ${day(it.at)}", style = MaterialTheme.typography.bodyMedium, color = quiet) }
                PrimaryButton("Start") { model.run = Run(test) }
            }
        }
    }
    catalog.sections.forEach { section ->
        item(section.title) { Heading(section.title) }
        item(section.title + "/rows") {
            Rows(section.slugs.mapNotNull(catalog::test)) { test ->
                LinkRow({ model.run = Run(test) }) {
                    Text(test.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text(test.blurb, style = MaterialTheme.typography.bodyMedium, color = quiet)
                }
            }
        }
    }
    item("private") { Note("Free. No account. Your answers stay on this phone.") }
}

// ---- History

@Composable
fun HistoryScreen(model: AppModel) {
    val results = model.results
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        if (model.mayAskForRating()) ReviewManagerFactory.create(context).run {
            requestReviewFlow().addOnSuccessListener { launchReviewFlow(context as Activity, it) }
        }
    }
    Page("History") {
        if (results.isEmpty()) {
            item("none") {
                Block {
                    Text("No results yet", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text("Take a test and your score shows here, with a chart once you have taken it twice.", color = quiet)
                    PrimaryButton("Choose a test") { model.tab = Tab.Tests }
                }
            }
            return@Page
        }
        val families = families(results)
        val shown = chosen.takeIf { it in families } ?: families.first()
        Catalog.shared.instruments[shown]?.let { ins ->
            item("chart") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (families.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        families.forEach { f ->
                            FilterChip(f == shown, { chosen = f }, { Text(Catalog.shared.instruments[f]?.name ?: f) })
                        }
                    }
                    ScoreChart(ins, line(results, shown))
                }
            }
        }
        item("heading") { Heading("Results") }
        item("rows") {
            Rows(results) { r ->
                LinkRow({ model.opened = r }) {
                    Text(dayAndTime(r.at), style = MaterialTheme.typography.bodyMedium, color = quiet)
                    r.parts.forEach { p ->
                        Catalog.shared.instruments[p.key]?.let { ins ->
                            Row {
                                Text(ins.name, Modifier.weight(1f), fontWeight = FontWeight.Medium)
                                Text("${p.score} of ${ins.max}", color = quiet)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScoreChart(ins: Instrument, points: List<Pair<Long, Int>>) = Block {
    val (_, last) = points.last()
    Text(ins.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    Text("Last: $last of ${ins.max}, ${ins.band(last).label.lowercase()}", color = quiet)
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val small = MaterialTheme.typography.labelMedium.copy(color = quiet)
    val words = points.joinToString(". ", "Chart of your ${ins.name} scores. ") { (at, score) -> "${day(at)}: $score" }
    Canvas(Modifier.fillMaxWidth().height(200.dp).semantics { contentDescription = words }) {
        val numbers = measurer.measure("${ins.max}", small)
        val left = numbers.size.width + 8.dp.toPx()
        val bottom = size.height - numbers.size.height - 6.dp.toPx()
        val top = numbers.size.height / 2f
        val right = size.width - 8.dp.toPx()
        fun y(score: Int) = bottom - (bottom - top) * score / ins.max
        for (tick in listOf(0, ins.max)) {
            drawLine(colors.outlineVariant, Offset(left, y(tick)), Offset(size.width, y(tick)), 1.dp.toPx())
            val t = measurer.measure("$tick", small)
            drawText(t, topLeft = Offset(left - 8.dp.toPx() - t.size.width, y(tick) - t.size.height / 2f))
        }
        // As a path: Android 8 draws a plain line without its dashes.
        val cut = Path().apply { moveTo(left, y(ins.cut)); lineTo(size.width, y(ins.cut)) }
        drawPath(cut, colors.outline, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))))
        measurer.measure("${ins.cut}", small).let { drawText(it, topLeft = Offset(left - 8.dp.toPx() - it.size.width, y(ins.cut) - it.size.height / 2f)) }
        val first = points.first().first
        val span = (points.last().first - first).coerceAtLeast(1)
        val inset = 8.dp.toPx()
        fun x(at: Long) = if (points.size == 1) (left + right) / 2 else left + inset + (right - left - 2 * inset) * (at - first) / span
        if (points.size > 1) {
            val path = Path().apply { points.forEachIndexed { i, (at, score) -> if (i == 0) moveTo(x(at), y(score)) else lineTo(x(at), y(score)) } }
            drawPath(path, colors.primary, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        points.forEach { (at, score) ->
            drawCircle(colors.surfaceContainer, 6.5.dp.toPx(), Offset(x(at), y(score)))
            drawCircle(colors.primary, 4.5.dp.toPx(), Offset(x(at), y(score)))
        }
        for (at in listOf(first, points.last().first).distinctBy { short(it) }) {
            val t = measurer.measure(short(at), small)
            drawText(t, topLeft = Offset((x(at) - t.size.width / 2f).coerceIn(left, size.width - t.size.width), size.height - t.size.height))
        }
    }
    Text(
        (if (points.size < 2) "Take it again to see a line. " else "") + "Dashed line: from ${ins.cut}, a closer look is advised.",
        style = MaterialTheme.typography.bodySmall, color = quiet,
    )
}

private fun short(at: Long) = DateTimeFormatter.ofPattern("MMM d", Locale.US).format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))

// ---- Find care

@Composable
fun CareScreen(model: AppModel) {
    val context = LocalContext.current
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    val feed = model.feed?.takeIf { it.state == model.state }
    val rows = feed?.lists?.get("${model.care}|${model.payer}").orEmpty()
    Page("Find care") {
        item("choices") {
            Rows(
                listOf(
                    Triple("Your state", CareChoice.states.firstOrNull { it.id == model.state }?.label ?: "Choose", "state"),
                    Triple("Paying with", CareChoice.payers.firstOrNull { it.id == model.payer }?.label.orEmpty(), "payer"),
                    Triple("Kind of care", CareChoice.kinds.firstOrNull { it.id == model.care }?.label.orEmpty(), "care"),
                )
            ) { (name, value, id) ->
                LinkRow({ picking = id }) {
                    Text(name, style = MaterialTheme.typography.bodyMedium, color = quiet)
                    Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                }
            }
        }
        when {
            model.state.isEmpty() -> item("start") { Note("Choose your state to see online therapy you can start there, and what it costs you.") }
            feed == null -> item("reading") { Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { CircularProgressIndicator() } }
            rows.isEmpty() -> item("none") {
                Block {
                    Text("No listed option meets all of these choices in ${feed.name}. Ask your plan for an in-network clinician accepting new patients.")
                    if (model.payer != "self-pay") QuietButton("See prices without insurance") { model.choosePayer("self-pay") }
                    feed.plans[model.payer]?.let { page -> QuietButton("More about this plan") { context.browse(page) } }
                }
            }
            else -> {
                item("count") { Heading("${rows.size} you can start in ${feed.name}") }
                items(rows, key = { it.key }) { row -> CareRow(row) { context.browse(row.path) } }
                item("line") {
                    Note("Some of the links are from our partners. We might earn a commission if you click one. Prices are what each service publishes, checked ${feed.checkedDay}.")
                }
            }
        }
    }
    when (picking) {
        "state" -> Picker("Your state", CareChoice.states, model.state, { picking = null }, model::chooseState)
        "payer" -> Picker("Paying with", CareChoice.payers, model.payer, { picking = null }, model::choosePayer)
        "care" -> Picker("Kind of care", CareChoice.kinds, model.care, { picking = null }, model::chooseCare)
    }
}

@Composable
private fun CareRow(row: CareFeed.Row, open: () -> Unit) = Rows(listOf(row)) {
    LinkRow(open, R.drawable.ic_out) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Logo(row.name, row.logo)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(row.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(row.cost, fontWeight = FontWeight.Medium)
                row.facts.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = quiet) }
            }
        }
    }
}

/** The service's logo from our site, with its first letter until it arrives. */
@Composable
private fun Logo(name: String, path: String) {
    val context = LocalContext.current
    var image by remember(path) { mutableStateOf(Logos.held(path)) }
    LaunchedEffect(path) { if (image == null) image = Logos.load(context, path) }
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier.size(44.dp).clip(shape).background(Color.White).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape).clearAndSetSemantics {},
        Alignment.Center,
    ) {
        image?.let { Image(it.asImageBitmap(), null, Modifier.padding(5.dp)) }
            ?: Text(name.take(1), style = MaterialTheme.typography.titleMedium, color = Color(0xFF595959), textAlign = TextAlign.Center)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Picker(title: String, choices: List<Choice>, chosen: String, close: () -> Unit, pick: (String) -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(close, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Text(title, Modifier.padding(horizontal = 20.dp, vertical = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        LazyColumn(Modifier.navigationBarsPadding()) {
            items(choices, key = { it.id }) { c ->
                Row(
                    Modifier.fillMaxWidth().selectable(c.id == chosen, role = Role.RadioButton) {
                        pick(c.id)
                        scope.launch { sheet.hide() }.invokeOnCompletion { close() }
                    }.heightIn(52.dp).padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(c.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    if (c.id == chosen) Icon(painterResource(R.drawable.ic_check), null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

// ---- About

@Composable
fun AboutScreen(model: AppModel) {
    val context = LocalContext.current
    var asking by rememberSaveable { mutableStateOf(false) }
    Page("About") {
        item("help") {
            Block {
                Text("If you need help now", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text("988 is the Suicide & Crisis Lifeline, free at any hour in the US. If you are in danger now, call 911.")
                PrimaryButton("Call 988", danger = true, icon = R.drawable.ic_call) { context.call988() }
                QuietButton("Text 988", icon = R.drawable.ic_sms) { context.text988(null) }
            }
        }
        item("answers") {
            Block {
                Text("Your answers", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text("Your answers and scores are kept on this phone only. We never receive them, and they are left out of backups, so they do not move to a new phone. When you look for care, the app loads your state's list from our site and sends nothing else about you.")
                if (model.results.isNotEmpty()) QuietButton("Delete all results", icon = R.drawable.ic_delete) { asking = true }
            }
        }
        item("tests") {
            Block {
                Text("The tests", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text("Every questionnaire is shown in its publisher's own words and scored by its publisher's own rules. A score can say that a closer look is worth it. It cannot diagnose you; a doctor or therapist can. This app is not a medical device.")
            }
        }
        item("site") { Heading("OnlineTherapy.me") }
        item("links") {
            Rows(
                listOf(
                    "About each test and its sources" to "/mental-health-tests", "Website" to "/", "Contact us" to "/contact",
                    "Privacy policy" to "/legal/privacy", "Terms of use" to "/legal/terms",
                )
            ) { (words, path) -> LinkRow({ context.browse(path) }, R.drawable.ic_out) { Text(words, style = MaterialTheme.typography.bodyLarge) } }
        }
        item("who") { Note("We compare online therapy services. We are not a clinic and give no medical care. O-mega Enterprise, Inc.") }
    }
    if (asking) Sure("Delete every result on this phone?", { asking = false }, model::removeAll)
}
