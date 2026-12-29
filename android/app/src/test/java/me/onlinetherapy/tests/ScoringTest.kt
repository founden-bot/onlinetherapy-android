package me.onlinetherapy.tests

import java.io.File
import java.util.Locale
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ScoringTest {
    @Serializable class Case(val key: String, val answers: List<Int>, val score: Int, val band: String, val pattern: Boolean? = null)

    private val ios = File("../../ios")

    @Before fun load() = Catalog.load(File(ios, "App/tests.json").readText())

    /** The cases are scored by the site's own code (android/tools/vectors.mts). */
    @Test fun `scores every test as the site does`() {
        val cases = json.decodeFromString<List<Case>>(File("src/test/resources/vectors.json").readText())
        assertEquals(Catalog.shared.instruments.keys, cases.map { it.key }.toSet())
        for (c in cases) {
            val ins = Catalog.shared.instruments.getValue(c.key)
            val where = "${c.key} ${c.answers}"
            assertEquals(where, c.score, ins.score(c.answers))
            assertEquals(where, c.band, ins.band(c.score).label)
            assertEquals(where, c.pattern, ins.pcl5PatternMet(c.answers))
        }
        println("${cases.size} cases, ${cases.map { it.key }.distinct().size} questionnaires")
    }

    @Test fun `the question about self-harm decides what is shown first`() {
        fun phq(last: Int, key: String = "phq-9") = TestResult("phq-9", listOf(TestResult.Part(key, List(8) { 0 } + last, last)))
        assertFalse(phq(0).needsHelpNow)
        for (n in 1..3) { assertTrue(phq(n).needsHelpNow); assertTrue(phq(n, "phq-9-es").needsHelpNow) }
        assertFalse(TestResult("gad-7", listOf(TestResult.Part("gad-7", List(7) { 3 }, 21))).needsHelpNow)
    }

    @Test fun `every test has its pages and every result can be read as text`() {
        assertNotNull(Catalog.shared.test(Catalog.shared.featured))
        assertEquals(Catalog.shared.tests.size, 1 + Catalog.shared.sections.sumOf { it.slugs.size })
        for (t in Catalog.shared.tests) {
            assertEquals(t.instruments.size, t.parts.size)
            val run = Run(t)
            t.parts.forEachIndexed { p, ins -> ins.items.indices.forEach { run.answers[p][it] = ins.options.first().value } }
            val r = run.finish(stopped = false)
            val text = r.asText()
            t.parts.forEach { ins -> ins.items.forEach { assertTrue(it.text in text) } }
            assertFalse("null" in text)
        }
    }

    @Test fun `a trauma screen answered no at its first question scores 0`() {
        val run = Run(Catalog.shared.test("pc-ptsd-5")!!)
        assertEquals(Run.Step.Gate, run.steps[1])
        val r = run.finish(stopped = true)
        assertEquals(0, r.parts.single().score)
        assertTrue("No traumatic event reported." in r.asText())
    }

    @Test fun `every state has a packed list for every choice`() {
        val all = json.decodeFromString<Map<String, CareFeed>>(File(ios, "Shared/care.json").readText())
        assertEquals(CareChoice.states.map { it.id }.toSet(), all.keys)
        for (feed in all.values) {
            assertTrue(feed.checkedDay.contains(", 202"))
            for (k in CareChoice.kinds) for (p in CareChoice.payers) assertNotNull("${feed.state} ${k.id}|${p.id}", feed.lists["${k.id}|${p.id}"])
            assertTrue(feed.lists.values.flatten().all { it.path.startsWith("/") && it.logo.startsWith("/") })
        }
    }

    @Test fun `a page address keeps its part and says it comes from this app`() {
        assertEquals("https://onlinetherapy.me/services/rula?utm_source=android_app&utm_medium=app", Site.page("/services/rula"))
        assertEquals("https://onlinetherapy.me/es/x?utm_source=android_app&utm_medium=app#terapeutas", Site.page("/es/x#terapeutas"))
        assertEquals("Dec 29, 2026", day(1798545600000 - 3600_000, Locale.US).replace('\u202f', ' '))
    }
}
