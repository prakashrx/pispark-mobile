package io.github.prakashrx.pispark

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.prakashrx.pispark.lock.Lock
import io.github.prakashrx.pispark.lock.LockScreen
import io.github.prakashrx.pispark.servers.ServerList
import io.github.prakashrx.pispark.servers.Store
import io.github.prakashrx.pispark.web.ServerScreen

/** The server list, or one server's PiSpark; the lock covers both. The app opens on the server used last. */
@Composable
fun App(
    store: Store,
    lock: Lock,
) {
    val saved by store.saved.collectAsStateWithLifecycle()
    var openId by rememberSaveable { mutableStateOf(saved.last) }
    // A pairing link opens pairing once; every later visit opens the server's home.
    var start by rememberSaveable { mutableStateOf<String?>(null) }
    val open = saved.servers.find { it.id == openId }

    Box(Modifier.fillMaxSize()) {
        if (open == null) {
            ServerList(
                saved = saved,
                lockAvailable = lock.available(),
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
