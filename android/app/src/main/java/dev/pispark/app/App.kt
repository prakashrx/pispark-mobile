package dev.pispark.app

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.pispark.app.lock.Lock
import dev.pispark.app.lock.LockScreen
import dev.pispark.app.servers.ServerList
import dev.pispark.app.servers.ServerSheet
import dev.pispark.app.servers.ServerState
import dev.pispark.app.servers.Store
import dev.pispark.app.servers.fetchNow
import dev.pispark.app.updates.Update
import dev.pispark.app.updates.checkForUpdate
import dev.pispark.app.web.FromPage
import dev.pispark.app.web.ServerScreen
import kotlinx.coroutines.launch

/**
 * The server list, or one server's PiSpark; the lock covers both. The app opens on the server used last.
 * Pressing the server's name in PiSpark opens the sheet of servers, each with how it stands; switching
 * back to a server opens the screen it was on.
 */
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
    // What each server last said (its Now) and the screen it was on; kept while the app runs.
    var states by remember { mutableStateOf(mapOf<String, ServerState>()) }
    var where by remember { mutableStateOf(mapOf<String, String>()) }
    var sheet by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // The servers not on screen are asked when the sheet opens; the one on screen speaks for itself.
    LaunchedEffect(sheet) {
        if (!sheet) return@LaunchedEffect
        saved.servers.filter { it.id != openId }.forEach { server ->
            states = states + (server.id to ServerState.Asking)
            scope.launch {
                val answer = fetchNow(server.origin)
                answer?.let { store.nameFromServer(server.id, it.name) }
                states = states + (server.id to (answer?.let { ServerState.Known(it.now) } ?: ServerState.Unreachable))
            }
        }
    }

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
                onHeard = { message ->
                    when (message) {
                        is FromPage.Identity -> store.nameFromServer(open.id, message.name)
                        is FromPage.Now -> states = states + (open.id to ServerState.Known(message.now))
                        is FromPage.Where -> where = where + (open.id to message.route)
                        FromPage.Places -> sheet = true
                        FromPage.Hello -> Unit
                    }
                },
            )
            if (sheet) {
                ServerSheet(
                    servers = saved.servers,
                    current = open.id,
                    states = states,
                    update = update,
                    onPick = { server ->
                        sheet = false
                        if (server.id != open.id) {
                            openId = server.id
                            start = where[server.id]?.let { "${server.origin}/$it" }
                            store.setLast(server.id)
                        }
                    },
                    onAll = {
                        sheet = false
                        openId = null
                        start = null
                        store.setLast(null)
                    },
                    onUpdate = { context.startActivity(Intent(Intent.ACTION_VIEW, it.download.toUri())) },
                    onDismiss = { sheet = false },
                )
            }
        }
        if (lock.locked) LockScreen(onUnlock = lock::prompt)
    }
}
