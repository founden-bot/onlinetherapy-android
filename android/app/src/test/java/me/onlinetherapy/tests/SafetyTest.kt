package me.onlinetherapy.tests

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.work.Configuration
import androidx.work.WorkManager
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The rule nothing may break: a self-harm answer above "Not at all" shows 988 at once, first on the result, and that result offers no service. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h891dp-420dpi")
class SafetyTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var model: AppModel

    @Before fun load() {
        val app = RuntimeEnvironment.getApplication()
        Catalog.load(app)
        if (!WorkManager.isInitialized()) WorkManager.initialize(app, Configuration.Builder().build())
        model = AppModel(app)
        rule.setContent { AppTheme { Root(model) } }
    }

    /** A high score everywhere, and the ninth question answered by a press. */
    private fun answer(slug: String, ninth: Int, seen: (TestText) -> Unit) {
        val run = Run(Catalog.shared.test(slug)!!)
        val text = run.test.text
        run.answers.forEachIndexed { p, a -> a.indices.forEach { if (p != 0 || it != 8) a[it] = 2 } }
        rule.runOnIdle { model.run = run; run.at = 9 }
        rule.onNodeWithText(run.test.parts[0].options[ninth].label).performScrollTo().performClick()
        seen(text)
        rule.runOnIdle { model.finish(run, false) }
        rule.waitForIdle()
    }

    @Test fun anyThoughtOfSelfHarmShows988AndNoService() {
        for (slug in listOf("phq-9", "phq-9-and-gad-7", "phq-9-gad-7-spanish")) for (ninth in 1..3) {
            answer(slug, ninth) { rule.onNodeWithText(it.call).assertIsDisplayed() }
            val result = model.run!!.result!!
            val text = result.test!!.text
            val offer = result.test!!.careLabel
            assertTrue("$slug $ninth", result.needsHelpNow)
            rule.onNodeWithText(text.call).assertIsDisplayed()
            val score = rule.onNodeWithText(text.yourScore(result.test!!.parts[0].name)).getUnclippedBoundsInRoot()
            assertTrue("988 stands above the score", rule.onNodeWithText(text.call).getUnclippedBoundsInRoot().bottom <= score.top)
            rule.onAllNodesWithText(offer).assertCountEquals(0)
        }
    }

    @Test fun withoutSuchAThoughtAHighScoreOffersCare() {
        answer("phq-9-and-gad-7", 0) { rule.onAllNodesWithText(it.call).assertCountEquals(0) }
        val text = model.run!!.result!!.test!!.text
        val offer = model.run!!.result!!.test!!.careLabel
        rule.onAllNodesWithText(text.call).assertCountEquals(0)
        rule.onNodeWithText(offer).assertExists()
    }

    @Test fun aResultIsKeptAndDeletingLeavesNothing() {
        answer("phq-9", 0) {}
        val file = File(RuntimeEnvironment.getApplication().filesDir, "results.json")
        rule.waitUntil(5_000) { file.exists() }
        assertEquals(listOf(16), ResultStore(file).read().map { it.parts[0].score })
        rule.runOnIdle { model.removeAll() }
        rule.waitUntil(5_000) { !file.exists() }
        assertTrue(ResultStore(file).read().isEmpty())
    }
}
