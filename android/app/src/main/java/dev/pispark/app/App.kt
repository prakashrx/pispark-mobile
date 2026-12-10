package dev.pispark.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.pispark.app.lock.Lock
import dev.pispark.app.lock.LockScreen
import dev.pispark.app.notify.startNotifications
import dev.pispark.app.pairing.AddressPage
import dev.pispark.app.pairing.ConfirmPairing
import dev.pispark.app.pairing.FirstRun
import dev.pispark.app.pairing.PairingLink
import dev.pispark.app.pairing.Scanner
import dev.pispark.app.servers.ComingIn
import dev.pispark.app.servers.EdgeHandles
import dev.pispark.app.servers.EdgeSwitch
import dev.pispark.app.servers.Home
import dev.pispark.app.servers.OpenPages
import dev.pispark.app.servers.Server
import dev.pispark.app.servers.ServerSwitcher
import dev.pispark.app.servers.SharePicker
import dev.pispark.app.servers.Store
import dev.pispark.app.settings.AboutPage
import dev.pispark.app.settings.SettingsPage
import dev.pispark.app.ui.Shortcut
import dev.pispark.app.ui.publishShortcuts
import dev.pispark.app.updates.Update
import dev.pispark.app.updates.Updating
import dev.pispark.app.updates.installUpdate
import dev.pispark.app.updates.isNewer
import dev.pispark.app.updates.latestRelease
import dev.pispark.app.web.FromPage
import dev.pispark.app.web.ServerScreen
import dev.pispark.app.web.Swipe
import dev.pispark.app.widget.keepForWidget
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** The app's own pages, shown when no server is open. */
private enum class Page { Home, Scan, Address, Settings, About }

/**
 * The app opens on Now, across every server (or, with none yet, the first run); a shortcut, notification or
 * the widget opens its server.
 * The servers opened lately stay loaded behind the one on screen. Pressing the server's name in PiSpark
 * goes to all servers; the lock covers everything.
 */
@Composable
fun App(
    store: Store,
    lock: Lock,
    asked: MutableStateFlow<Shortcut?>,
    shared: MutableStateFlow<String?>,
) {
    val saved by store.saved.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // The app starts on Now, across every server: a server that can't be reached never holds it up.
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var page by rememberSaveable { mutableStateOf(Page.Home) }
    // The servers' pages kept loaded, latest first: where each opened, what it is asked to show, where it is.
    var pages by remember { mutableStateOf(OpenPages()) }
    var scanned by remember { mutableStateOf<PairingLink?>(null) }
    // How each server stands, live while the app is on screen.
    val states by context.watch.states.collectAsStateWithLifecycle()
    // The screen on view last, for the app icon's "back to" shortcut: which server, its route and title.
    var lastScreen by remember { mutableStateOf<Pair<String, Pair<String, String>>?>(null) }
    // Releases ask for the newest release once per start (an update when it is newer); debug builds are installed by hand.
    var latest by remember { mutableStateOf<Update?>(null) }
    val update = latest?.takeIf { isNewer(it.version, BuildConfig.VERSION_NAME) }
    var updating by remember { mutableStateOf<Updating?>(null) }
    val startUpdate: (Update) -> Unit = { found ->
        scope.launch { installUpdate(context, found) { updating = it } }
    }
    LaunchedEffect(Unit) { if (!BuildConfig.DEBUG) latest = latestRelease() }
    // An update went in since the app last ran: Home says so once.
    var updated by remember {
        mutableStateOf(saved.ran?.takeIf { isNewer(BuildConfig.VERSION_NAME, it) }?.let { BuildConfig.VERSION_NAME })
    }
    LaunchedEffect(Unit) { if (saved.ran != BuildConfig.VERSION_NAME) store.setRan(BuildConfig.VERSION_NAME) }
    // The server switcher, from the server's name in its page.
    var switching by remember { mutableStateOf(false) }
    // Back from Android's install confirmation without the app restarting: it was refused or failed, so offer it again.
    var away by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        if (away && updating == Updating.Installing) updating = Updating.Failed
        away = false
        onPauseOrDispose { away = true }
    }
    // Notifications that are on keep going: the connection starts with the app, should Android have stopped it.
    LaunchedEffect(saved.notify.on) { if (saved.notify.on) startNotifications(context) }

    val servers = saved.servers
    val open = servers.find { it.id == openId }
    // A server removed takes its page with it.
    LaunchedEffect(servers) { pages = pages.keeping(servers) }
    val kept = pages.pages.filter { page -> servers.any { it.id == page.id } }

    fun show(
        server: Server,
        start: String? = null,
        route: String? = null,
    ) {
        // Where it was last, even from an earlier run: opening a server goes back there.
        pages = pages.show(server, start, route, place = saved.places[server.id])
        openId = server.id
        store.setLast(server.id)
    }

    fun home() {
        openId = null
        page = Page.Home
        store.setLast(null)
    }

    // Shared from another app: with one server it goes there; with more, the person picks one.
    val sharing by shared.collectAsStateWithLifecycle()
    val shareTo = { server: Server, text: String ->
        show(server)
        pages = pages.shared(server.id, text)
        shared.value = null
    }
    LaunchedEffect(sharing, servers) {
        val text = sharing ?: return@LaunchedEffect
        if (servers.size == 1) shareTo(servers.single(), text)
    }

    // A home-screen shortcut: go to its server, and its screen when it names one.
    val shortcut by asked.collectAsStateWithLifecycle()
    LaunchedEffect(shortcut, servers) {
        val wanted = shortcut ?: return@LaunchedEffect
        servers.find { it.id == wanted.server }?.let { show(it, route = wanted.route) }
        asked.value = null
    }
    LaunchedEffect(servers) { keepForWidget(context, servers) }
    // The app icon's shortcuts follow the servers and the screen on view, a moment after it settles.
    LaunchedEffect(servers, lastScreen) {
        delay(2_000)
        val last = lastScreen?.let { (id, screen) -> servers.find { it.id == id }?.let { it to screen } }
        publishShortcuts(context, servers, last)
    }

    // Swiping across a page, or dragging an edge handle: the server coming in beside the one on screen.
    val switch = remember { EdgeSwitch() }
    val haptics = LocalHapticFeedback.current
    val swipe =
        remember(servers, openId) {
            val at = servers.indexOfFirst { it.id == openId }
            if (at < 0 || servers.size < 2) {
                null
            } else {
                object : Swipe {
                    override fun drag(by: Float) {
                        scope.launch { if (switch.moveBy(by)) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
                    }

                    override fun end(flung: Boolean) {
                        scope.launch { switch.release(flung) { show(servers[(at + it).mod(servers.size)]) } }
                    }
                }
            }
        }
    val current = servers.indexOfFirst { it.id == openId }
    val direction by remember { derivedStateOf { switch.direction } }
    val coming = if (current >= 0 && servers.size >= 2 && direction != 0) servers[(current + direction).mod(servers.size)] else null

    Box(Modifier.fillMaxSize().onSizeChanged { switch.width = it.width }) {
        kept.forEach { loaded ->
            val id = loaded.id
            val server = servers.first { it.id == id }
            val visible = id == openId
            val shown = visible || id == coming?.id
            key(id) {
                Box(
                    Modifier
                        .zIndex(if (shown) 1f else 0f)
                        .alpha(if (shown) 1f else 0f)
                        .graphicsLayer { translationX = if (shown) switch.shift(neighbour = !visible) else 0f },
                ) {
                    ServerScreen(
                        server = server,
                        start = loaded.start,
                        state = states[id],
                        visible = visible,
                        atHome = loaded.where == "#/",
                        onClose = ::home,
                        go = loaded.go,
                        onGone = { pages = pages.gone(id) },
                        share = loaded.share,
                        onShared = { pages = pages.shared(id, null) },
                        swipe = swipe.takeIf { visible },
                        onHeard = { message ->
                            when (message) {
                                is FromPage.Identity -> {
                                    store.nameFromServer(id, message.name)
                                }

                                is FromPage.Now -> {
                                    // The page says how it stands; what it runs is still what it last said.
                                    context.watch.heard(id, message.now)
                                }

                                is FromPage.Where -> {
                                    pages = pages.at(id, message.route)
                                    store.setPlace(id, message.route)
                                    if (visible && message.route != "#/" && message.title.isNotEmpty()) {
                                        lastScreen = id to (message.route to message.title)
                                    }
                                }

                                FromPage.Places -> {
                                    if (visible) switching = true
                                }

                                is FromPage.Hello -> {
                                    pages = pages.touch(id, message.touch)
                                }

                                FromPage.NotifySettings -> {
                                    if (visible) {
                                        home()
                                        page = Page.Settings
                                    }
                                }

                                is FromPage.Touch -> {}
                            }
                        },
                    )
                }
            }
        }
        coming?.takeIf { pages[it.id] == null }?.let { ComingIn(it, states[it.id], switch) }
        // A PiSpark from before can't say where it scrolls sideways: its page keeps the edge handles.
        if (open != null && servers.size >= 2 && pages[open.id]?.touch != true) {
            EdgeHandles(switch, servers, current, onSwitch = { show(it) })
        }
        if (open == null) {
            Box(Modifier.zIndex(2f)) {
                when (page) {
                    Page.Home -> {
                        if (servers.isEmpty()) {
                            FirstRun(onScan = { page = Page.Scan }, onType = { page = Page.Address })
                        } else {
                            Home(
                                servers = servers,
                                states = states,
                                update = update?.takeIf { it.version != saved.hidden },
                                updated = updated,
                                onUpdatedSaid = { updated = null },
                                onOpen = { server, route -> show(server, route = route) },
                                onAdd = { page = Page.Scan },
                                onSettings = { page = Page.Settings },
                                onAbout = { page = Page.About },
                                store = store,
                                offer = !saved.notify.on && !saved.notify.offered,
                                notify = saved.notify,
                            )
                        }
                    }

                    Page.Scan -> {
                        Scanner(
                            onFound = { scanned = it },
                            onType = { page = Page.Address },
                            onClose = { page = Page.Home },
                        )
                    }

                    Page.Address -> {
                        AddressPage(
                            onOpen = { address ->
                                page = Page.Home
                                show(store.add("", address.origin), address.start)
                            },
                            onPairing = { scanned = it },
                            onBack = { page = Page.Home },
                        )
                    }

                    Page.Settings -> {
                        SettingsPage(
                            notify = saved.notify,
                            onNotify = store::setNotify,
                            lock = saved.lock.takeIf { lock.available() },
                            onLock = store::setLock,
                            update = update,
                            onAbout = { page = Page.About },
                            onBack = { page = Page.Home },
                        )
                    }

                    Page.About -> {
                        AboutPage(
                            latest = latest,
                            newer = update != null,
                            updating = updating,
                            onUpdate = startUpdate,
                            onBack = { page = Page.Settings },
                        )
                    }
                }
            }
        }
        scanned?.let { link ->
            ConfirmPairing(
                link,
                onPaired = { name ->
                    scanned = null
                    page = Page.Home
                    // The code's name is the server's own, not one the person gave: the server may still rename itself.
                    val server = store.add("", link.origin)
                    store.nameFromServer(server.id, name)
                    show(server)
                },
                onDismiss = { scanned = null },
            )
        }
        if (switching && open != null && !lock.locked) {
            ServerSwitcher(
                servers = servers,
                states = states,
                current = openId,
                onPick = {
                    switching = false
                    show(it)
                },
                onHome = {
                    switching = false
                    home()
                },
                onDismiss = { switching = false },
            )
        }
        sharing?.takeIf { servers.size > 1 && !lock.locked }?.let { text ->
            SharePicker(
                text = text,
                servers = servers.sortedByDescending { it.id == saved.last },
                onPick = { shareTo(it, text) },
                onDismiss = { shared.value = null },
            )
        }
        if (lock.locked) {
            Box(Modifier.zIndex(3f)) { LockScreen(onUnlock = lock::prompt) }
        }
    }
}
