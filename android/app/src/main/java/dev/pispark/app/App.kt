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
import dev.pispark.app.servers.Server
import dev.pispark.app.servers.ServerState
import dev.pispark.app.servers.ServerSwitcher
import dev.pispark.app.servers.SharePicker
import dev.pispark.app.servers.Store
import dev.pispark.app.servers.fetchNow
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
import dev.pispark.app.widget.heardForWidget
import dev.pispark.app.widget.keepForWidget
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** The app's own pages, shown when no server is open. */
private enum class Page { Home, Scan, Address, Settings, About }

/** How many servers keep their page loaded, so switching back is instant and lands where it was. */
private const val KEPT = 3

/**
 * The app opens on the server used last; without one, on all servers (or, with none yet, the first run).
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
    var openId by rememberSaveable { mutableStateOf(saved.last) }
    var page by rememberSaveable { mutableStateOf(Page.Home) }
    // The servers kept loaded, latest first, and the page each opened on first (a pairing link opens pairing once).
    var kept by remember { mutableStateOf(listOfNotNull(openId)) }
    var starts by remember {
        // The server the app opens on goes back to where it was.
        val first = saved.servers.find { it.id == openId }
        mutableStateOf(listOfNotNull(first?.let { server -> saved.places[server.id]?.let { server.id to "${server.origin}/$it" } }).toMap())
    }
    // A screen to show in a server already loaded (a tap on all servers): its page opens it.
    var goes by remember { mutableStateOf(mapOf<String, String>()) }
    // Something shared from another app, on its way to the page of the server the person chose.
    var shares by remember { mutableStateOf(mapOf<String, String>()) }
    var scanned by remember { mutableStateOf<PairingLink?>(null) }
    // What each server last said (its Now) and the screen it was on; kept while the app runs.
    var states by remember { mutableStateOf(mapOf<String, ServerState>()) }
    var where by remember { mutableStateOf(mapOf<String, String>()) }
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
    kept = kept.filter { id -> servers.any { it.id == id } }

    fun show(
        server: Server,
        start: String? = null,
        route: String? = null,
    ) {
        val origin = server.origin
        if (server.id !in kept) {
            // Where it was last, even from an earlier run: opening a server goes back there.
            val place = route ?: where[server.id] ?: saved.places[server.id]
            starts = starts + (server.id to (start ?: place?.let { "$origin/$it" } ?: "$origin/"))
        } else if (route != null) {
            goes = goes + (server.id to route)
        }
        kept = (listOf(server.id) + kept.filterNot { it == server.id }).take(KEPT)
        openId = server.id
        store.setLast(server.id)
    }

    fun home() {
        openId = null
        page = Page.Home
        store.setLast(null)
    }

    // Servers not on screen are asked how they stand while all servers show; the one on screen speaks for itself.
    val asking = open == null && page == Page.Home
    LaunchedEffect(asking, servers.size) {
        if (!asking) return@LaunchedEffect
        servers.filter { it.id != openId }.forEach { server ->
            if (states[server.id] == null) states = states + (server.id to ServerState.Asking)
            scope.launch {
                val answer = fetchNow(server.origin)
                answer?.let {
                    store.nameFromServer(server.id, it.name)
                    heardForWidget(context, server, it.now)
                }
                states =
                    states +
                    (server.id to (answer?.let { ServerState.Known(it.now, it.version, it.update, it.apps) } ?: ServerState.Unreachable))
            }
        }
    }

    // Shared from another app: with one server it goes there; with more, the person picks one.
    val sharing by shared.collectAsStateWithLifecycle()
    val shareTo = { server: Server, text: String ->
        shares = shares + (server.id to text)
        show(server)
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
    // The servers whose page says where it scrolls sideways itself: a swipe anywhere on them moves between servers.
    var touches by remember { mutableStateOf(setOf<String>()) }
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
        kept.forEach { id ->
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
                        start = starts[id] ?: "${server.origin}/",
                        visible = visible,
                        atHome = where[id] == "#/",
                        onClose = ::home,
                        go = goes[id],
                        onGone = { goes = goes - id },
                        share = shares[id],
                        onShared = { shares = shares - id },
                        swipe = swipe.takeIf { visible },
                        onHeard = { message ->
                            when (message) {
                                is FromPage.Identity -> {
                                    store.nameFromServer(id, message.name)
                                }

                                is FromPage.Now -> {
                                    // The page says how it stands; what it runs is still what it last said.
                                    val known = states[id] as? ServerState.Known
                                    val heard =
                                        ServerState.Known(
                                            message.now,
                                            known?.version.orEmpty(),
                                            known?.update,
                                            known?.apps.orEmpty(),
                                        )
                                    states = states + (id to heard)
                                }

                                is FromPage.Where -> {
                                    where = where + (id to message.route)
                                    store.setPlace(id, message.route)
                                    if (visible && message.route != "#/" && message.title.isNotEmpty()) {
                                        lastScreen = id to (message.route to message.title)
                                    }
                                }

                                FromPage.Places -> {
                                    if (visible) switching = true
                                }

                                is FromPage.Hello -> {
                                    touches = if (message.touch) touches + id else touches - id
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
        coming?.takeIf { it.id !in kept }?.let { ComingIn(it, states[it.id], switch) }
        // A PiSpark from before can't say where it scrolls sideways: its page keeps the edge handles.
        if (open != null && servers.size >= 2 && open.id !in touches) {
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
