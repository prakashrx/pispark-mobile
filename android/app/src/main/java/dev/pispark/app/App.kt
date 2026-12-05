package dev.pispark.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.pispark.app.lock.Lock
import dev.pispark.app.lock.LockScreen
import dev.pispark.app.servers.ServerList
import dev.pispark.app.servers.Store
import dev.pispark.app.updates.Update
import dev.pispark.app.updates.checkForUpdate
import dev.pispark.app.web.ServerScreen

/** The server list, or one server's PiSpark; the lock covers both. The app opens on the server used last. */
@Composable
fun App(
    store: Store,
    lock: Lock,
) {
    val saved by store.saved.collectAsStateWithLifecycle()
    var openId by rememberSaveable { mutableStateOf(saved.last) }
    // A pairing link opens pairing once; every later visit opens the server's home.
    // Not saved: after the app is restored, a used pairing link would only show pairing again.
    var start by remember { mutableStateOf<String?>(null) }
    val open = saved.servers.find { it.id == openId }
    // Releases check for a newer release once per start; debug builds are installed by hand.
    var update by remember { mutableStateOf<Update?>(null) }
    LaunchedEffect(Unit) { if (!BuildConfig.DEBUG) update = checkForUpdate(BuildConfig.VERSION_CODE) }

    Box(Modifier.fillMaxSize()) {
        if (open == null) {
            ServerList(
                saved = saved,
                lockAvailable = lock.available(),
                update = update,
                onOpen = { server, first ->
                    openId = server.id
                    start = first
                    store.setLast(server.id)
                },
                store = store,
            )
        } else {
            ServerScreen(
                server = open,
                start = start ?: "${open.origin}/",
                onClose = {
                    openId = null
                    start = null
                    store.setLast(null)
                },
            )
        }
        if (lock.locked) LockScreen(onUnlock = lock::prompt)
    }
}
