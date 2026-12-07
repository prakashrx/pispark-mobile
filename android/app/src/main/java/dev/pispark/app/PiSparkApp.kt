package dev.pispark.app

import android.app.Application
import dev.pispark.app.servers.Store
import java.io.File

/** The app's process: the one [Store], shared by the screen and the notifications that run without it. */
class PiSparkApp : Application() {
    val store by lazy { Store(File(filesDir, "saved.json")) }
}

/** The one [Store] of this app's process. */
val android.content.Context.store get() = (applicationContext as PiSparkApp).store
