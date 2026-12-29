package me.onlinetherapy.tests

import android.util.AtomicFile
import java.io.File
import kotlinx.serialization.builtins.ListSerializer

/**
 * The results on this phone: one file in the app's own folder, which no other app can read, left out of backups and of a
 * transfer to a new phone (data_extraction_rules.xml). So what the app tells people is exactly true.
 */
class ResultStore(file: File) {
    private val file = AtomicFile(file)
    private val format = ListSerializer(TestResult.serializer())

    fun read(): List<TestResult> = runCatching { json.decodeFromString(format, file.readFully().decodeToString()) }
        .getOrDefault(emptyList()).filter { it.test != null }.sortedByDescending { it.at }

    fun write(results: List<TestResult>) {
        if (results.isEmpty()) return file.delete()
        val out = file.startWrite()
        try {
            out.write(json.encodeToString(format, results).encodeToByteArray())
            file.finishWrite(out)
        } catch (e: java.io.IOException) {
            file.failWrite(out)
        }
    }
}

/** The questionnaires with a result, the one taken last first. */
fun families(results: List<TestResult>): List<String> =
    results.flatMap { it.parts }.mapNotNull { Catalog.shared.instruments[it.key]?.family }.distinct()

/** The scores of one questionnaire over time, oldest first. */
fun line(results: List<TestResult>, family: String): List<Pair<Long, Int>> = results.sortedBy { it.at }.mapNotNull { r ->
    r.parts.firstOrNull { Catalog.shared.instruments[it.key]?.family == family }?.let { r.at to it.score }
}
