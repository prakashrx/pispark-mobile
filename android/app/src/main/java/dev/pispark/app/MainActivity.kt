package dev.pispark.app

import android.content.Intent
import android.os.Bundle
import android.webkit.WebView
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import dev.pispark.app.lock.Lock
import dev.pispark.app.servers.Store
import dev.pispark.app.ui.PiSparkTheme
import dev.pispark.app.ui.Shortcut
import dev.pispark.app.ui.shortcutOf
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

/** The app's one screen. A FragmentActivity because the system's fingerprint prompt needs one. */
class MainActivity : FragmentActivity() {
    /** Where a home-screen shortcut asked to go, until the app has gone there. */
    private val asked = MutableStateFlow<Shortcut?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
        val store = Store(File(filesDir, "saved.json"))
        val lock = Lock(this, store)
        lifecycle.addObserver(lock)
        if (savedInstanceState == null) asked.value = shortcutOf(intent)
        setContent { PiSparkTheme { App(store, lock, asked) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        shortcutOf(intent)?.let { asked.value = it }
    }
}
