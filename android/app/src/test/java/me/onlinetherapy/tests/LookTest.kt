package me.onlinetherapy.tests

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.work.Configuration
import androidx.work.WorkManager
import java.io.File
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Draws every screen without a phone, into app/build/look, to be looked at: light, dark, and at twice the text size on a narrow phone. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h891dp-420dpi")
class LookTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Before fun load() {
        val app = RuntimeEnvironment.getApplication()
        Catalog.load(app)
        if (!WorkManager.isInitialized()) WorkManager.initialize(app, Configuration.Builder().build())
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        val out = File("build/look/$name.png").apply { parentFile!!.mkdirs() }
        out.outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun kept(model: AppModel) {
        val phq = listOf(listOf(2, 2, 2, 3, 2, 2, 2, 1, 0), listOf(2, 2, 2, 2, 2, 1, 2, 1, 0), listOf(1, 2, 2, 2, 1, 1, 2, 0, 0), listOf(1, 1, 2, 2, 1, 1, 1, 0, 0), listOf(1, 1, 1, 1, 1, 1, 0, 0, 0))
        phq.forEachIndexed { i, a ->
            val run = Run(Catalog.shared.test("phq-9-and-gad-7")!!)
            a.forEachIndexed { q, v -> run.answers[0][q] = v }
            repeat(7) { run.answers[1][it] = (4 - i).coerceIn(0, 3).coerceAtMost(if (it % 2 == 0) 3 else 1) }
            model.add(run.finish(false).copy(at = 1_798_500_000_000 - (4 - i) * 14L * 86_400_000))
        }
    }

    private fun walk(mark: String) {
        val model = AppModel(RuntimeEnvironment.getApplication())
        rule.setContent { AppTheme { Root(model) } }
        shot("$mark-1-tests")
        rule.runOnIdle { model.run = Run(Catalog.shared.test("phq-9-and-gad-7")!!) }
        shot("$mark-2-intro")
        rule.runOnIdle { model.run!!.apply { answers[0][0] = 1; at = 1 } }
        shot("$mark-3-question")
        rule.runOnIdle { model.run!!.at = 9 }
        rule.onNodeWithText("Several days").performScrollTo().performClick()
        shot("$mark-4-crisis")
        rule.runOnIdle { model.run!!.apply { listOf(2, 2, 3, 2, 1, 2, 1, 1, 0).forEachIndexed { i, v -> answers[0][i] = v }; repeat(7) { answers[1][it] = 1 + it % 2 }; model.finish(this, false) } }
        shot("$mark-5-result")
        rule.runOnIdle { model.run = Run(Catalog.shared.test("asrs-adhd")!!).apply { at = 1; answers[0][0] = 3 } }
        shot("$mark-6-adhd")
        rule.runOnIdle { model.run = Run(Catalog.shared.test("phq-9-gad-7-spanish")!!).apply { at = 1 } }
        shot("$mark-7-spanish")
        rule.runOnIdle { model.run = null; model.removeAll(); kept(model); model.tab = Tab.History }
        shot("$mark-8-history")
        rule.runOnIdle { model.show(CareFeed.parse(RuntimeEnvironment.getApplication().assets.open("care/TX.json").bufferedReader().readText())!!); model.tab = Tab.Care }
        shot("$mark-9-care")
        rule.runOnIdle { model.tab = Tab.About }
        shot("$mark-10-about")
        rule.runOnIdle { model.tab = Tab.Care }
        rule.onNodeWithText("Paying with").performClick()
        shot("$mark-11-payers")
    }

    @Test fun light() = walk("light")

    @Test @Config(qualifiers = "w411dp-h891dp-night-420dpi") fun dark() = walk("dark")

    @Test @Config(qualifiers = "w320dp-h640dp-320dpi", fontScale = 2f) fun large() = walk("large")
}
