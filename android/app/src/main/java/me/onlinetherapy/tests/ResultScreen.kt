package me.onlinetherapy.tests

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ResultBody(model: AppModel, result: TestResult) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
    val context = LocalContext.current
    val test = result.test ?: return@Column
    val text = test.text
    if (result.needsHelpNow) CrisisCard(text)
    result.parts.forEach { part -> Catalog.shared.instruments[part.key]?.let { Score(it, part, result.stopped, text) } }
    Text(text.notDiagnosis, Modifier.padding(horizontal = 4.dp))
    if (!result.needsHelpNow && result.reachedCutOff) {
        PrimaryButton(test.careLabel) { test.carePage?.let(context::browse) ?: model.findCare(test.care) }
    }
    QuietButton(text.share, icon = R.drawable.ic_share) { context.shareText(result.asText()) }
    if (test.care == "anxiety" && text === TestText.en && test.slug !in setOf("ace-test", "autism-test")) Remind()
    Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text.sources, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        (test.sources + test.parts.map { it.notice }.distinct()).forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = quiet) }
        TextButton({ context.browse(test.page) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text(text.scoring) }
        Text(text.kept, style = MaterialTheme.typography.bodySmall, color = quiet)
    }
}

@Composable
private fun Score(ins: Instrument, part: TestResult.Part, stopped: Boolean, text: TestText) = Block {
    val band = ins.band(part.score)
    Text(text.yourScore(ins.name), style = MaterialTheme.typography.bodyMedium, color = quiet)
    Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("${part.score}", Modifier.alignByBaseline(), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
        Text("${text.of} ${ins.max}", Modifier.alignByBaseline(), style = MaterialTheme.typography.titleLarge, color = quiet)
    }
    Text(band.label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    BandBar(ins, part.score)
    Text(if (stopped) "The screen ends here with a score of 0, because it asks about the effects of a traumatic event." else band.meaning)
    ins.pcl5PatternMet(part.answers)?.let { Text(if (it) text.pattern else text.noPattern, style = MaterialTheme.typography.bodyMedium, color = quiet) }
}

@Composable
private fun Remind() = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf(false) }
    var weeks by rememberSaveable { mutableIntStateOf(0) }
    var said by rememberSaveable { mutableStateOf<String?>(null) }

    fun set() {
        said = if (Reminder.allowed(context)) {
            val day = Reminder.set(context, weeks).format(DateTimeFormatter.ofPattern("MMMM d", Locale.US))
            "You will get one reminder on $day. It does not name the test."
        } else "Notifications are off for this app. You can turn them on in your phone's settings."
    }
    val ask = rememberLauncherForActivityResult(RequestPermission()) { set() }
    Box {
        QuietButton("Remind me to take it again", icon = R.drawable.ic_bell) { open = true }
        DropdownMenu(open, { open = false }) {
            listOf(2, 4).forEach { n ->
                DropdownMenuItem({ Text("In $n weeks", style = MaterialTheme.typography.bodyLarge) }, onClick = {
                    open = false
                    weeks = n
                    if (Reminder.needsAsking(context)) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else set()
                })
            }
        }
    }
    said?.let { Note(it) }
}

/** A kept result, opened from the history. */
@Composable
fun SavedResultScreen(model: AppModel, result: TestResult) = Column(Modifier.fillMaxSize().statusBarsPadding()) {
    var asking by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ model.opened = null }) { Icon(painterResource(R.drawable.ic_back), "Back") }
        Text(dayAndTime(result.at), Modifier.weight(1f).padding(horizontal = 8.dp), style = MaterialTheme.typography.titleMedium)
        IconButton({ asking = true }) { Icon(painterResource(R.drawable.ic_delete), "Delete this result") }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) { ResultBody(model, result) }
    if (asking) Sure("Delete this result?", { asking = false }) {
        model.opened = null
        model.remove(result)
    }
}

@Composable
fun Sure(question: String, leave: () -> Unit, delete: () -> Unit) = AlertDialog(
    onDismissRequest = leave,
    title = { Text(question, style = MaterialTheme.typography.titleLarge) },
    text = { Text("It cannot be brought back.") },
    confirmButton = { TextButton({ leave(); delete() }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
    dismissButton = { TextButton(leave) { Text("Cancel") } },
)
