package me.onlinetherapy.tests

import android.content.Context
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

val json = Json { ignoreUnknownKeys = true }

/**
 * The questionnaires, exactly as the site holds them (ios/tools/export-tests.mts writes tests.json). Nothing here rewords,
 * drops or adds a question: a validated questionnaire is valid only as written.
 */
@Serializable
class Catalog(val featured: String, val sections: List<Section>, val tests: List<Test>, val instruments: Map<String, Instrument>) {
    @Serializable class Section(val title: String, val slugs: List<String>)

    fun test(slug: String) = tests.firstOrNull { it.slug == slug }

    companion object {
        lateinit var shared: Catalog
            private set

        fun load(text: String) { shared = json.decodeFromString(text) }
        fun load(context: Context) = load(context.assets.open("tests.json").bufferedReader().readText())
    }
}

@Serializable
class Test(
    val slug: String,
    val label: String,
    val blurb: String,
    val instruments: List<String>,
    val care: String,
    val careLabel: String,
    val sources: List<String>,
    /** Its page on our site: how it is scored, how well it works, and every source. */
    val page: String,
    /** Where the button on a result leads when the general list cannot say who fits: the page of our site that names them. */
    val carePage: String? = null,
) {
    val parts get() = instruments.mapNotNull { Catalog.shared.instruments[it] }
    val text get() = TestText.of(parts.firstOrNull()?.lang)
    val questions get() = parts.sumOf { it.items.size }
}

@Serializable
class Instrument(
    val key: String,
    val lang: String? = null,
    val name: String,
    val fullName: String,
    val measures: String,
    val period: String,
    val stem: String,
    val intro: String? = null,
    val introOnScreen: String? = null,
    val gate: Gate? = null,
    val options: List<Option>,
    val items: List<Item>,
    val impact: Impact? = null,
    val max: Int,
    val cut: Int,
    val bands: List<Band>,
    val safetyItem: Int? = null,
    val notice: String,
) {
    @Serializable class Option(val label: String, val value: Int)

    @Serializable
    class Item(
        val text: String,
        /** Geriatric scale: the answer that scores the point. */
        val pointFor: String? = null,
        /** ASRS: the lowest answer inside the darkly shaded area, which is what counts. */
        val shadedFrom: Int? = null,
        /** An item that counts the other way round. */
        val reversedFrom: Int? = null,
    )

    @Serializable class Band(val min: Int, val max: Int, val label: String, val meaning: String)
    @Serializable class Gate(val intro: String, val examples: List<String>, val question: String)
    @Serializable class Impact(val question: String, val options: List<String>)

    /** The Spanish form of a test keeps one line with the English one in the history: same questions, same score. */
    val family get() = key.removeSuffix("-es")

    fun points(item: Item, value: Int): Int = when {
        item.pointFor != null -> if ((value == 1) == (item.pointFor == "yes")) 1 else 0
        item.shadedFrom != null -> if (value >= item.shadedFrom) 1 else 0
        item.reversedFrom != null -> item.reversedFrom - value
        else -> value
    }

    fun score(answers: List<Int>) = items.zip(answers).sumOf { (item, value) -> points(item, value) }

    fun band(total: Int) = bands.firstOrNull { total in it.min..it.max } ?: bands.last()

    /** The pattern the VA gives beside the PCL-5 total: symptoms rated Moderately or higher, by cluster. */
    fun pcl5PatternMet(v: List<Int>): Boolean? {
        if (key != "pcl-5" || v.size != 20) return null
        fun n(r: IntRange) = r.count { v[it - 1] >= 2 }
        return n(1..5) >= 1 && n(6..7) >= 1 && n(8..14) >= 2 && n(15..20) >= 2
    }
}

/** One finished questionnaire. Kept on this phone only (see ResultStore). */
@Serializable
data class TestResult(
    val slug: String,
    val parts: List<Part>,
    /** The question that decides whether the rest is asked was answered no (PC-PTSD-5). */
    val stopped: Boolean = false,
    /** The unscored question after the scored ones: the option chosen. */
    val impact: Int? = null,
    val at: Long = System.currentTimeMillis(),
    val id: String = UUID.randomUUID().toString(),
) {
    @Serializable data class Part(val key: String, val answers: List<Int>, val score: Int)

    val test get() = Catalog.shared.test(slug)

    /** An answer above 0 to the question about being better off dead or self-harm. */
    val needsHelpNow get() = parts.any { p ->
        val i = Catalog.shared.instruments[p.key]?.safetyItem
        i != null && (p.answers.getOrNull(i) ?: 0) > 0
    }

    val reachedCutOff get() = parts.any { p -> p.score >= (Catalog.shared.instruments[p.key]?.cut ?: Int.MAX_VALUE) }

    /** The result as plain text, to hand to a doctor or therapist. */
    fun asText(): String {
        val test = test ?: return ""
        val t = test.text
        val blocks = parts.mapNotNull { p ->
            val ins = Catalog.shared.instruments[p.key] ?: return@mapNotNull null
            val head = "${ins.name} (${ins.period}), ${day(at, t.locale)}: ${p.score} ${t.of} ${ins.max}, ${ins.band(p.score).label}."
            if (stopped) return@mapNotNull "$head No traumatic event reported."
            (listOf(head) + p.answers.mapIndexed { i, v ->
                "${i + 1}. ${ins.items[i].text}: ${ins.options.firstOrNull { it.value == v }?.label ?: v}"
            }).joinToString("\n")
        }.toMutableList()
        val question = test.parts.mapNotNull { it.impact }.lastOrNull()
        if (impact != null && question != null) question.options.getOrNull(impact)?.let { blocks += "${t.difficulty}: $it" }
        blocks += t.notDiagnosis
        return blocks.joinToString("\n\n")
    }
}

fun day(at: Long, locale: Locale = Locale.US): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))

fun dayAndTime(at: Long): String =
    DateTimeFormatter.ofPattern("MMM d, yyyy, h:mm a", Locale.US).format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))

/** The words around a questionnaire, in the questionnaire's own language. */
class TestText(
    val locale: Locale, val crisisTitle: String, val crisisBody: String, val call: String, val sms: String, val smsBody: String?,
    val of: String, val notDiagnosis: String, val difficulty: String, val next: String, val back: String, val close: String, val start: String,
    val notScored: String, val done: String, val kept: String, val share: String, val sources: String, val scoring: String,
    val pattern: String, val noPattern: String,
    val question: (Int, Int) -> String, val about: (Instrument) -> String, val yourScore: (String) -> String,
) {
    companion object {
        fun of(lang: String?) = if (lang == "es") es else en

        val en = TestText(
            locale = Locale.US,
            crisisTitle = "Please talk to someone today.",
            crisisBody = "You answered that you have had thoughts of being better off dead or of hurting yourself. In the US you can call or text 988, the Suicide & Crisis Lifeline, free at any hour. If you are in danger now, call 911.",
            call = "Call 988", sms = "Text 988", smsBody = null,
            of = "of",
            notDiagnosis = "A questionnaire is not a diagnosis. A doctor or therapist can tell you what is behind your score.",
            difficulty = "Difficulty with work, home or people",
            next = "Continue", back = "Back", close = "Close", start = "Start", notScored = "Not scored", done = "Done",
            kept = "Saved on this phone only.",
            share = "Share with my doctor", sources = "Sources", scoring = "How this score is worked out",
            pattern = "Your answers also fit the pattern of symptoms the VA gives for a provisional PTSD diagnosis, which a clinician has to confirm.",
            noPattern = "Your answers do not fit the pattern of symptoms the VA gives for a provisional PTSD diagnosis.",
            question = { n, total -> "Question $n of $total" },
            about = { "${it.items.size} questions about ${it.period}. It measures ${it.measures}." },
            yourScore = { "Your $it score" },
        )

        val es = TestText(
            locale = Locale.forLanguageTag("es-US"),
            crisisTitle = "Por favor, hable con alguien hoy.",
            crisisBody = "Usted respondió que ha tenido pensamientos de que estaría mejor muerto(a) o de lastimarse. En Estados Unidos puede llamar al 988 y oprimir el 2 para español, o enviar la palabra AYUDA por mensaje de texto al 988. Es gratis, a cualquier hora. Si está en peligro ahora, llame al 911.",
            call = "Llamar al 988", sms = "Enviar AYUDA al 988", smsBody = "AYUDA",
            of = "de",
            notDiagnosis = "Un cuestionario no es un diagnóstico. Un médico o terapeuta puede decirle qué hay detrás de su puntaje.",
            difficulty = "Dificultad con el trabajo, el hogar o las personas",
            next = "Continuar", back = "Atrás", close = "Cerrar", start = "Empezar", notScored = "No suma puntos", done = "Listo",
            kept = "Guardado solo en este teléfono.",
            share = "Compartir con mi médico", sources = "Fuentes", scoring = "Cómo se calcula este puntaje",
            pattern = "", noPattern = "",
            question = { n, total -> "Pregunta $n de $total" },
            about = { "${it.items.size} preguntas sobre ${it.period}. Mide ${it.measures}." },
            yourScore = { "Puntaje del $it" },
        )
    }
}
