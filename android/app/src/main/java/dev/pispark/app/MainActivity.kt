package dev.pispark.app

import android.content.Intent
import android.os.Bundle
import android.webkit.WebView
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import dev.pispark.app.lock.Lock
import dev.pispark.app.ui.PiSparkTheme
import dev.pispark.app.ui.Shortcut
import dev.pispark.app.ui.shortcutOf
import kotlinx.coroutines.flow.MutableStateFlow

/** Whether the app is on screen: what arrives meanwhile is shown without a sound. */
@Volatile
var onScreen = false

/** The app's one screen. A FragmentActivity because the system's fingerprint prompt needs one. */
class MainActivity : FragmentActivity() {
    /** Where a home-screen shortcut asked to go, until the app has gone there. */
    private val asked = MutableStateFlow<Shortcut?>(null)

    /** Text shared from another app, until the person has chosen where it goes. */
    private val shared = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
        val store = store
        val lock = Lock(this, store)
        lifecycle.addObserver(lock)
        if (savedInstanceState == null) {
            asked.value = shortcutOf(intent)
            shared.value = sharedText(intent)
        }
        setContent { PiSparkTheme { App(store, lock, asked, shared) } }
    }

    // While the app is on screen its servers are watched, so how each stands is live.
    override fun onStart() {
        super.onStart()
        watch.hold("screen")
    }

    override fun onStop() {
        watch.release("screen")
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        onScreen = true
    }

    override fun onPause() {
        super.onPause()
        onScreen = false
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        shortcutOf(intent)?.let { asked.value = it }
        sharedText(intent)?.let { shared.value = it }
    }
}

/** What another app shared: its text (a link, a passage) after its subject when it gives one. */
fun sharedText(intent: Intent?): String? {
    if (intent?.action != Intent.ACTION_SEND) return null
    val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
    val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim().orEmpty()
    return listOf(subject, text)
        .filter { it.isNotEmpty() }
        .distinct()
        .joinToString("\n")
        .take(8000)
        .ifEmpty { null }
}
