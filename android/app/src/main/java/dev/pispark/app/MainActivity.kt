package dev.pispark.app

import android.os.Bundle
import android.webkit.WebView
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import dev.pispark.app.lock.Lock
import dev.pispark.app.servers.Store
import dev.pispark.app.ui.PiSparkTheme
import java.io.File

/** The app's one screen. A FragmentActivity because the system's fingerprint prompt needs one. */
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
        val store = Store(File(filesDir, "saved.json"))
        val lock = Lock(this, store)
        lifecycle.addObserver(lock)
        setContent { PiSparkTheme { App(store, lock) } }
    }
}
