package me.onlinetherapy.tests

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The list of recent apps shows no picture of a score. A screenshot the reader takes still works.
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
        enableEdgeToEdge()
        setContent { AppTheme { Root(model) } }
    }

    override fun onStart() {
        super.onStart()
        model.loadCare()
    }
}

/** Neutral greys and one azure, for buttons and what is selected only. */
private val Light = lightColorScheme(
    primary = Color(0xFF0F63BD), onPrimary = Color.White, primaryContainer = Color(0xFFE1EEFB), onPrimaryContainer = Color(0xFF0A3F7A),
    secondaryContainer = Color(0xFFE1EEFB), onSecondaryContainer = Color(0xFF0A3F7A), error = Color(0xFFB72121), onError = Color.White,
    background = Color(0xFFF4F4F5), onBackground = Color(0xFF171717), surface = Color(0xFFF4F4F5), onSurface = Color(0xFF171717),
    surfaceVariant = Color(0xFFE9E9EB), onSurfaceVariant = Color(0xFF595959), surfaceTint = Color.White,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFE9E9EB), outline = Color(0xFF8C8C8C), outlineVariant = Color(0xFFE3E3E5),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF6CB2F5), onPrimary = Color(0xFF06284D), primaryContainer = Color(0xFF123E6C), onPrimaryContainer = Color(0xFFDCECFD),
    secondaryContainer = Color(0xFF123E6C), onSecondaryContainer = Color(0xFFDCECFD), error = Color(0xFFF28B82), onError = Color(0xFF3B0907),
    background = Color(0xFF111111), onBackground = Color(0xFFEDEDED), surface = Color(0xFF111111), onSurface = Color(0xFFEDEDED),
    surfaceVariant = Color(0xFF2C2C2D), onSurfaceVariant = Color(0xFFB3B3B3), surfaceTint = Color(0xFF1C1C1D),
    surfaceContainerLowest = Color(0xFF1C1C1D), surfaceContainerLow = Color(0xFF1C1C1D), surfaceContainer = Color(0xFF1C1C1D),
    surfaceContainerHigh = Color(0xFF242425), surfaceContainerHighest = Color(0xFF2C2C2D), outline = Color(0xFF7A7A7A), outlineVariant = Color(0xFF303031),
)

/** The system's own face, without the wide letter spacing Material gives running text. */
private val Type = Typography().run {
    copy(bodyLarge = bodyLarge.copy(letterSpacing = 0.sp), bodyMedium = bodyMedium.copy(letterSpacing = 0.sp), bodySmall = bodySmall.copy(letterSpacing = 0.sp))
}

@Composable
fun AppTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = Type, content = content)

@Composable
internal fun Root(model: AppModel) {
    val run = model.run
    if (run != null) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { RunScreen(model, run) }
        return
    }
    val holder = rememberSaveableStateHolder()
    BackHandler(enabled = model.opened != null || model.tab != Tab.Tests) { if (model.opened != null) model.opened = null else model.tab = Tab.Tests }
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            // The names under the icons stop growing where four of them would no longer fit; everything above grows on.
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.25f))) {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                Tab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = tab == model.tab,
                        onClick = {
                            model.opened = null
                            model.tab = tab
                        },
                        icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                        label = { Text(tab.words, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        colors = NavigationBarItemDefaults.colors(selectedTextColor = MaterialTheme.colorScheme.onSurface),
                    )
                }
            }
            }
        },
    ) { room ->
        Box(Modifier.padding(bottom = room.calculateBottomPadding())) {
            val opened = model.opened.takeIf { model.tab == Tab.History }
            holder.SaveableStateProvider("${model.tab}/${opened?.id}") {
                when {
                    opened != null -> SavedResultScreen(model, opened)
                    model.tab == Tab.Tests -> TestsScreen(model)
                    model.tab == Tab.History -> HistoryScreen(model)
                    model.tab == Tab.Care -> CareScreen(model)
                    else -> AboutScreen(model)
                }
            }
        }
    }
}
