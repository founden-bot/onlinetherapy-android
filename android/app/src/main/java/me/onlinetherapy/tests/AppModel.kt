package me.onlinetherapy.tests

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class Tab(val words: String, val icon: Int) {
    Tests("Tests", R.drawable.ic_list),
    History("History", R.drawable.ic_chart),
    Care("Find care", R.drawable.ic_care),
    About("About", R.drawable.ic_info),
}

/** One questionnaire being answered: where the reader is, and what they chose so far. Nothing of it is kept until it is finished. */
class Run(val test: Test) {
    sealed interface Step {
        data object Intro : Step
        data object Gate : Step
        data class Question(val part: Int, val index: Int) : Step
        data object Impact : Step
    }

    val steps: List<Step> = buildList {
        add(Step.Intro)
        if (test.parts.any { it.gate != null }) add(Step.Gate)
        test.parts.forEachIndexed { p, ins -> ins.items.indices.forEach { add(Step.Question(p, it)) } }
        if (test.parts.any { it.impact != null }) add(Step.Impact)
    }
    var at by mutableIntStateOf(0)
    var gate by mutableStateOf<Int?>(null)
    var impact by mutableStateOf<Int?>(null)
    val answers = test.parts.map { ins -> mutableStateListOf<Int?>().apply { repeat(ins.items.size) { add(null) } } }
    var result by mutableStateOf<TestResult?>(null)

    fun finish(stopped: Boolean) = TestResult(
        slug = test.slug,
        parts = test.parts.mapIndexed { p, ins ->
            val given = if (stopped) emptyList() else answers[p].filterNotNull()
            TestResult.Part(ins.key, given, ins.score(given))
        },
        stopped = stopped,
        impact = impact,
    )
}

class AppModel(app: Application) : AndroidViewModel(app) {
    private val store = ResultStore(File(app.filesDir, "results.json"))
    private val choices = app.getSharedPreferences("choices", 0)
    private val writing = Mutex()
    /** Outlives the screen, so a result finished or deleted just before the app is closed is still written. */
    private val disk = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    var tab by mutableStateOf(Tab.Tests)
    var run by mutableStateOf<Run?>(null)
    /** The kept result that is open over the history. */
    var opened by mutableStateOf<TestResult?>(null)
    var results by mutableStateOf(store.read())
        private set

    var state by mutableStateOf(choices.getString("state", "")!!)
        private set
    var payer by mutableStateOf(choices.getString("payer", "self-pay")!!)
        private set
    var care by mutableStateOf(choices.getString("care", "anxiety")!!)
        private set
    var feed by mutableStateOf<CareFeed?>(null)
        private set
    private var reading: Job? = null

    fun chooseState(id: String) { state = id; keep("state", id); loadCare() }
    fun choosePayer(id: String) { payer = id; keep("payer", id) }
    fun chooseCare(id: String) { care = id; keep("care", id) }
    private fun keep(name: String, value: String) = choices.edit { putString(name, value) }

    /** The list this phone holds for the chosen state is there at once; the site's own takes its place when it arrives. */
    fun loadCare() {
        val wanted = state
        if (wanted.isEmpty()) return
        reading?.cancel()
        reading = viewModelScope.launch {
            if (feed?.state != wanted) CareFeed.held(getApplication(), wanted)?.let { feed = it }
            CareFeed.fresh(getApplication(), wanted)?.let { feed = it }
        }
    }

    internal fun show(list: CareFeed) { state = list.state; feed = list }

    fun findCare(kind: String) {
        run = null
        opened = null
        chooseCare(kind)
        tab = Tab.Care
    }

    fun finish(run: Run, stopped: Boolean) {
        val made = run.finish(stopped)
        run.result = made
        add(made)
    }

    fun add(r: TestResult) = save((results + r).sortedByDescending { it.at })

    fun remove(r: TestResult) = save(results.filter { it.id != r.id })

    fun removeAll() {
        save(emptyList())
        Reminder.clear(getApplication())
    }

    private fun save(now: List<TestResult>) {
        results = now
        disk.launch { writing.withLock { store.write(results) } }
    }

    /** Google's own rating card is asked for at most once, from someone who has come back to their results. */
    fun mayAskForRating(): Boolean {
        if (choices.getBoolean("asked", false) || results.size < 3 || results.first().needsHelpNow) return false
        choices.edit { putBoolean("asked", true) }
        return true
    }
}
