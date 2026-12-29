package me.onlinetherapy.tests

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** What the site lists for one state (its /ios/care/<state>.json, made from the same data as its own comparison). */
@Serializable
class CareFeed(
    val state: String,
    val name: String,
    val checked: String,
    val lists: Map<String, List<Row>>,
    /** Our page about each insurance plan, for a reader the list has nothing for. */
    val plans: Map<String, String> = emptyMap(),
) {
    @Serializable
    class Row(val key: String, val name: String, val cost: String, val facts: List<String> = emptyList(), val path: String, val logo: String)

    /** The day the prices were checked, as a date a reader knows. */
    val checkedDay: String get() = runCatching { DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.US).format(LocalDate.parse(checked)) }.getOrDefault(checked)

    companion object {
        private fun kept(context: Context, state: String) = File(context.cacheDir, "care-$state.json")

        /**
         * What this phone already holds: the newer of the list read last and the one this version of the app came with.
         * Every list says when its prices were checked.
         */
        suspend fun held(context: Context, state: String): CareFeed? = withContext(Dispatchers.IO) {
            val last = runCatching { kept(context, state).readText() }.getOrNull()?.let(::parse)
            val packed = runCatching { context.assets.open("care/$state.json").bufferedReader().readText() }.getOrNull()?.let(::parse)
            listOfNotNull(last, packed).maxByOrNull { it.checked }
        }

        /** The state's list as the site has it now, or nothing without a connection. */
        suspend fun fresh(context: Context, state: String): CareFeed? = withContext(Dispatchers.IO) {
            val text = Site.read("/ios/care/$state.json")?.decodeToString() ?: return@withContext null
            parse(text)?.also { runCatching { kept(context, state).writeText(text) } }
        }

        fun parse(text: String): CareFeed? = runCatching { json.decodeFromString<CareFeed>(text) }.getOrNull()
    }
}

object Site {
    private const val HOME = "https://onlinetherapy.me"
    private val agent = "OnlineTherapyTests/${BUILD} (Android; +$HOME)"
    private const val BUILD = "1.0"

    /**
     * A page of our site, marked so our visit counts can tell the app's readers from others. It never carries a score or
     * an answer.
     */
    fun page(path: String): String {
        val (page, part) = path.split("#", limit = 2).let { it[0] to it.getOrNull(1) }
        return "$HOME$page?utm_source=android_app&utm_medium=app${part?.let { "#$it" }.orEmpty()}"
    }

    fun read(path: String): ByteArray? = runCatching {
        val c = URL(HOME + path).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.setRequestProperty("User-Agent", agent)
        try {
            if (c.responseCode == 200) c.inputStream.use { it.readBytes() } else null
        } finally {
            c.disconnect()
        }
    }.getOrNull()
}

/** The services' logos, read from our site once and kept in the app's cache. */
object Logos {
    private val held = ConcurrentHashMap<String, Bitmap>()

    fun held(path: String): Bitmap? = held[path]

    suspend fun load(context: Context, path: String): Bitmap? = held[path] ?: withContext(Dispatchers.IO) {
        val kept = File(context.cacheDir, "logo" + path.replace('/', '-'))
        fun picture(bytes: ByteArray?) = bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        // Kept only once it is a picture: a hotel's sign-in page can answer in its place.
        (picture(runCatching { kept.readBytes() }.getOrNull())
            ?: Site.read(path)?.let { b -> picture(b)?.also { runCatching { kept.writeBytes(b) } } })?.also { held[path] = it }
    }
}

class Choice(val id: String, val label: String)

object CareChoice {
    val kinds = listOf(
        Choice("anxiety", "Therapy"), Choice("psychiatry", "Medication"), Choice("adhd", "ADHD evaluation"),
        Choice("couples", "Couples therapy"), Choice("teen", "Teen therapy"),
    )
    val payers = listOf(
        Choice("self-pay", "No insurance"), Choice("bcbs", "Blue Cross Blue Shield"), Choice("aetna", "Aetna"), Choice("cigna", "Cigna"),
        Choice("unitedhealthcare", "UnitedHealthcare / Optum"), Choice("medicaid", "Medicaid"), Choice("medicare", "Medicare"),
        Choice("tricare", "TRICARE"), Choice("humana", "Humana"), Choice("kaiser", "Kaiser Permanente"), Choice("oscar", "Oscar Health"),
        Choice("any", "Other insurance"),
    )
    val states = listOf(
        "AL" to "Alabama", "AK" to "Alaska", "AZ" to "Arizona", "AR" to "Arkansas", "CA" to "California", "CO" to "Colorado",
        "CT" to "Connecticut", "DE" to "Delaware", "DC" to "District of Columbia", "FL" to "Florida", "GA" to "Georgia", "HI" to "Hawaii",
        "ID" to "Idaho", "IL" to "Illinois", "IN" to "Indiana", "IA" to "Iowa", "KS" to "Kansas", "KY" to "Kentucky", "LA" to "Louisiana",
        "ME" to "Maine", "MD" to "Maryland", "MA" to "Massachusetts", "MI" to "Michigan", "MN" to "Minnesota", "MS" to "Mississippi",
        "MO" to "Missouri", "MT" to "Montana", "NE" to "Nebraska", "NV" to "Nevada", "NH" to "New Hampshire", "NJ" to "New Jersey",
        "NM" to "New Mexico", "NY" to "New York", "NC" to "North Carolina", "ND" to "North Dakota", "OH" to "Ohio", "OK" to "Oklahoma",
        "OR" to "Oregon", "PA" to "Pennsylvania", "RI" to "Rhode Island", "SC" to "South Carolina", "SD" to "South Dakota",
        "TN" to "Tennessee", "TX" to "Texas", "UT" to "Utah", "VT" to "Vermont", "VA" to "Virginia", "WA" to "Washington",
        "WV" to "West Virginia", "WI" to "Wisconsin", "WY" to "Wyoming",
    ).map { Choice(it.first, it.second) }
}
