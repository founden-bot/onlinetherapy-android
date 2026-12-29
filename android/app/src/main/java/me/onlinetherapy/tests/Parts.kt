package me.onlinetherapy.tests

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

val Rounded = RoundedCornerShape(18.dp)
private val ButtonShape = RoundedCornerShape(14.dp)
val quiet @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

/** A tab's screen: its name on top, everything under it in one list. */
@Composable
fun Page(title: String, content: LazyListScope.() -> Unit) = LazyColumn(
    Modifier.statusBarsPadding(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
) {
    item("title") {
        Text(title, Modifier.padding(start = 4.dp, bottom = 4.dp).semantics { heading() }, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
    }
    content()
}

@Composable
fun Heading(words: String) = Text(
    words, Modifier.padding(start = 4.dp, top = 12.dp).semantics { heading() },
    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
)

@Composable
fun Note(words: String) = Text(words, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = quiet)

@Composable
fun Block(modifier: Modifier = Modifier, spacing: Int = 10, border: BorderStroke? = null, content: @Composable ColumnScope.() -> Unit) =
    Surface(modifier.fillMaxWidth(), shape = Rounded, color = MaterialTheme.colorScheme.surfaceContainer, border = border) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(spacing.dp), content = content)
    }

/** Rows that belong together on one card, with a line between them. */
@Composable
fun <T> Rows(items: List<T>, row: @Composable (T) -> Unit) =
    Surface(Modifier.fillMaxWidth(), shape = Rounded, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column {
            items.forEachIndexed { i, item ->
                if (i > 0) Surface(Modifier.fillMaxWidth().padding(start = 16.dp).heightIn(1.dp, 1.dp), color = MaterialTheme.colorScheme.outlineVariant) { Spacer(Modifier.size(1.dp)) }
                row(item)
            }
        }
    }

@Composable
fun LinkRow(onClick: () -> Unit, icon: Int = R.drawable.ic_chevron, content: @Composable ColumnScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(56.dp).padding(16.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp), content = content)
    Icon(painterResource(icon), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.outline)
}

@Composable
fun PrimaryButton(words: String, modifier: Modifier = Modifier, danger: Boolean = false, icon: Int? = null, onClick: () -> Unit) = Button(
    onClick, modifier.fillMaxWidth().heightIn(52.dp), shape = ButtonShape,
    colors = if (danger) ButtonDefaults.buttonColors(containerColor = Color(0xFFB72121), contentColor = Color.White) else ButtonDefaults.buttonColors(),
) { ButtonWords(words, icon) }

@Composable
fun QuietButton(words: String, modifier: Modifier = Modifier, icon: Int? = null, onClick: () -> Unit) = Button(
    onClick, modifier.fillMaxWidth().heightIn(50.dp), shape = ButtonShape,
    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface),
) { ButtonWords(words, icon) }

@Composable
private fun RowScope.ButtonWords(words: String, icon: Int?) {
    if (icon != null) {
        Icon(painterResource(icon), null, Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
    }
    Text(words, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
}

/**
 * The crisis line. Shown the moment an answer says someone has thought about being better off dead or about hurting
 * themselves, and first on that result, where nothing is offered for comparison.
 */
@Composable
fun CrisisCard(text: TestText) {
    val context = LocalContext.current
    Block(border = BorderStroke(1.dp, Color(0xFFB72121).copy(alpha = 0.5f))) {
        Text(text.crisisTitle, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(text.crisisBody)
        PrimaryButton(text.call, danger = true, icon = R.drawable.ic_call) { context.call988() }
        QuietButton(text.sms, icon = R.drawable.ic_sms) { context.text988(text.smsBody) }
    }
}

/** The total against the test's own bands: one segment for each, the reader's filled. */
@Composable
fun BandBar(ins: Instrument, total: Int) {
    val mine = ins.band(total)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            ins.bands.forEach { b ->
                Surface(
                    Modifier.weight((b.max - b.min + 1).toFloat()).heightIn(10.dp, 10.dp), shape = RoundedCornerShape(4.dp),
                    color = if (b === mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                ) { Box(Modifier.size(10.dp)) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("0", style = MaterialTheme.typography.labelMedium, color = quiet)
            Text("${ins.max}", style = MaterialTheme.typography.labelMedium, color = quiet)
        }
    }
}
