package dev.pispark.app

import android.app.Application
import dev.pispark.app.servers.ServerWatch
import dev.pispark.app.servers.Store
import dev.pispark.app.widget.heardForWidget
import java.io.File

/**
 * The app's process: the one [Store] and the one [ServerWatch], shared by the screen and the notifications
 * that run without it. The widget follows what the watch hears.
 */
class PiSparkApp : Application() {
    val store by lazy { Store(File(filesDir, "saved.json")) }
    val watch by lazy { ServerWatch(this, store) { server, state -> heardForWidget(this, server, state) } }
}

/** The one [Store] of this app's process. */
val android.content.Context.store get() = (applicationContext as PiSparkApp).store

/** The one [ServerWatch] of this app's process. */
val android.content.Context.watch get() = (applicationContext as PiSparkApp).watch
