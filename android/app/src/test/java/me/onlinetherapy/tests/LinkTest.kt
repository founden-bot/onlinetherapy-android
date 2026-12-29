package me.onlinetherapy.tests

import android.app.Application
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.work.Configuration
import androidx.work.WorkManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Where every button that leaves the app leads, to the letter (a phone's own log shows only the site's name). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h891dp-420dpi")
class LinkTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var model: AppModel
    private val app get() = RuntimeEnvironment.getApplication()
    private val mark = "utm_source=android_app&utm_medium=app"

    @Before fun load() {
        Catalog.load(app)
        if (!WorkManager.isInitialized()) WorkManager.initialize(app, Configuration.Builder().build())
        model = AppModel(app)
        rule.setContent { AppTheme { Root(model) } }
    }

    /** The mark stands before the part of the page an address names. */
    private fun marked(path: String) = "https://onlinetherapy.me" + if ("#" in path) path.replace("#", "?$mark#") else "$path?$mark"

    private fun press(words: String): Intent {
        rule.onNodeWithText(words).performScrollTo().performClick()
        rule.waitForIdle()
        return checkNotNull(shadowOf(rule.activity).nextStartedActivity) { "$words opened nothing" }
    }

    private fun result(slug: String, ninth: Int = 0): me.onlinetherapy.tests.Test {
        val run = Run(Catalog.shared.test(slug)!!)
        run.answers.forEach { a -> a.indices.forEach { a[it] = 2 } }
        run.test.parts[0].safetyItem?.let { run.answers[0][it] = ninth }
        rule.runOnIdle { model.run = run; model.finish(run, false) }
        return run.test
    }

    @Test fun aServiceOpensItsOwnPageOfOurSite() {
        val feed = CareFeed.parse(app.assets.open("care/TX.json").bufferedReader().readText())!!
        rule.runOnIdle { model.show(feed); model.tab = Tab.Care }
        val rows = feed.lists["${model.care}|${model.payer}"]!!
        for (row in rows.take(4)) {
            val sent = press(row.name)
            assertEquals(Intent.ACTION_VIEW, sent.action)
            assertEquals("https://onlinetherapy.me${row.path}?$mark", sent.dataString)
        }
    }

    @Test fun everyPackedListLeadsToOurOwnPagesOnly() = CareChoice.states.forEach { s ->
        val feed = CareFeed.parse(app.assets.open("care/${s.id}.json").bufferedReader().readText())!!
        assertEquals(s.id, feed.state)
        val paths = feed.lists.values.flatten().map { it.path } + feed.plans.values
        assertTrue(s.id, paths.isNotEmpty() && paths.all { it.startsWith("/") && !it.startsWith("//") && !it.startsWith("/go") })
    }

    @Test fun aResultLeadsToThePageThatExplainsIt() {
        for (slug in listOf("phq-9-and-gad-7", "gad-7", "asrs-adhd", "phq-9-gad-7-spanish")) {
            val test = result(slug)
            assertEquals(marked(test.page), press(test.text.scoring).dataString)
            test.carePage?.let { assertEquals(marked(it), press(test.careLabel).dataString) }
        }
    }

    @Test fun theCrisisButtonsReach988() {
        for ((slug, words) in listOf("phq-9" to null, "phq-9-gad-7-spanish" to "AYUDA")) {
            val text = result(slug, ninth = 1).text
            press(text.call).let { assertEquals(Intent.ACTION_DIAL to "tel:988", it.action to it.dataString) }
            press(text.sms).let { assertEquals(Triple(Intent.ACTION_SENDTO, "smsto:988", words), Triple(it.action, it.dataString, it.getStringExtra("sms_body"))) }
        }
    }
}
