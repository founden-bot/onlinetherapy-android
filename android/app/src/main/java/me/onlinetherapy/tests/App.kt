package me.onlinetherapy.tests

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.net.toUri

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Catalog.load(this)
        Reminder.createChannel(this)
    }
}

private fun Context.open(intent: Intent, otherwise: String) = try {
    startActivity(intent)
} catch (_: ActivityNotFoundException) {
    Toast.makeText(this, otherwise, Toast.LENGTH_LONG).show()
}

/** Opens a page of our site in the reader's own browser. */
fun Context.browse(path: String) = open(Intent(Intent.ACTION_VIEW, Site.page(path).toUri()), "No browser on this phone opens onlinetherapy.me")

/** Puts 988 in the phone's own dialer; the reader presses call. */
fun Context.call988() = open(Intent(Intent.ACTION_DIAL, "tel:988".toUri()), "Call 988 from any phone")

fun Context.text988(words: String?) = open(
    Intent(Intent.ACTION_SENDTO, "smsto:988".toUri()).apply { words?.let { putExtra("sms_body", it) } },
    "Text 988 from any phone",
)

fun Context.shareText(words: String) = open(
    Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, words), null),
    "No app on this phone can share text",
)
