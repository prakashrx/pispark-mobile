package dev.pispark.app.web

import android.Manifest
import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Environment
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import dev.pispark.app.BuildConfig
import dev.pispark.app.R
import dev.pispark.app.servers.Server
import dev.pispark.app.servers.ServerState
import dev.pispark.app.ui.SystemBarIcons
import kotlinx.coroutines.delay

/** Why a server's page isn't showing. */
private enum class Problem { Unreachable, Untrusted, Stopped }

/** How long a page may take to load before the app says it can't reach its server. */
private const val LOAD_MS = 15_000L

/** How long a page loads before the app says it is connecting: a quick one shows nothing in between. */
private const val CONNECTING_MS = 800L

/**
 * One server's own PiSpark web UI, filling the screen between the system bars and above the keyboard.
 * Back goes back in the page, then to the server list. What the page tells the app over the host contract
 * goes to [onHeard]. A server opened lately stays loaded but not [visible]: it takes no Back and doesn't
 * colour the system bars.
 */
@Composable
fun ServerScreen(
    server: Server,
    start: String,
    state: ServerState?,
    visible: Boolean,
    atHome: Boolean,
    onClose: () -> Unit,
    go: String? = null,
    onGone: () -> Unit = {},
    share: String? = null,
    onShared: () -> Unit = {},
    onHeard: (FromPage) -> Unit = {},
    swipe: Swipe? = null,
) {
    val context = LocalContext.current
    var problem by remember(server.id) { mutableStateOf<Problem?>(null) }
    // Each retry starts a fresh WebView: after a crashed page the old one can't be used again.
    var attempt by remember(server.id) { mutableIntStateOf(0) }
    // The page loaded (once, without an error); until then a server that never answers can't leave it blank.
    var loaded by remember(server.id, attempt) { mutableStateOf(false) }
    var pageColor by remember(server.id) { mutableStateOf<Int?>(null) }
    var pendingFiles by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val chooser =
        rememberLauncherForActivityResult(StartActivityForResult()) { result ->
            pendingFiles?.onReceiveValue(chosenFiles(result.resultCode, result.data))
            pendingFiles = null
        }
    val pickFiles by rememberUpdatedState { callback: ValueCallback<Array<Uri>>, intent: Intent ->
        pendingFiles?.onReceiveValue(null)
        pendingFiles = callback
        try {
            chooser.launch(intent)
            true
        } catch (_: ActivityNotFoundException) {
            pendingFiles = null
            false
        }
    }

    // A page asking for the camera (an image picker marked capture): Android asks the person the first time,
    // then the camera app takes one photo into the app's cache, which the page gets as the picked file.
    var pendingPhoto by remember { mutableStateOf<Pair<ValueCallback<Array<Uri>>, Uri>?>(null) }
    val camera =
        rememberLauncherForActivityResult(TakePicture()) { taken ->
            pendingPhoto?.let { (callback, uri) -> callback.onReceiveValue(if (taken) arrayOf(uri) else null) }
            pendingPhoto = null
        }
    val cameraAsk =
        rememberLauncherForActivityResult(RequestPermission()) { granted ->
            val (callback, uri) = pendingPhoto ?: return@rememberLauncherForActivityResult
            if (granted) {
                camera.launch(uri)
            } else {
                callback.onReceiveValue(null)
                pendingPhoto = null
            }
        }
    val takePhoto by rememberUpdatedState { callback: ValueCallback<Array<Uri>> ->
        pendingFiles?.onReceiveValue(null)
        pendingFiles = null
        pendingPhoto?.first?.onReceiveValue(null)
        val uri = newPhoto(context)
        pendingPhoto = callback to uri
        try {
            if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                camera.launch(uri)
            } else {
                cameraAsk.launch(Manifest.permission.CAMERA)
            }
            true
        } catch (_: ActivityNotFoundException) {
            pendingPhoto = null
            false
        }
    }

    // A page asking for the microphone, camera or location: Android asks the person the first time, then the page
    // hears back (it reads what was allowed itself). One question at a time: a new one answers the last as refused.
    var pendingAsk by remember { mutableStateOf<(() -> Unit)?>(null) }
    val phoneAsk =
        rememberLauncherForActivityResult(RequestMultiplePermissions()) {
            pendingAsk?.invoke()
            pendingAsk = null
        }
    val ask by rememberUpdatedState { permissions: Array<String>, then: () -> Unit ->
        val missing = permissions.filterNot { context.has(it) }
        if (missing.isEmpty()) {
            then()
        } else {
            pendingAsk?.invoke()
            pendingAsk = then
            phoneAsk.launch(missing.toTypedArray())
        }
    }

    // A page's video (or anything) in full screen: over the whole screen, system bars hidden; Back leaves it.
    var fullScreen by remember { mutableStateOf<Pair<View, WebChromeClient.CustomViewCallback>?>(null) }

    val heard by rememberUpdatedState(onHeard)
    val page = remember(server.id, attempt) { PageLink() }
    val frame = remember(server.id, attempt) { SwipeFrame(context) }
    frame.swipe = swipe
    val name by rememberUpdatedState(server.name)
    val webView =
        remember(server.id, attempt) {
            serverWebView(
                context = context,
                origin = server.origin,
                onProblem = { problem = it },
                onLoaded = { loaded = true },
                onPageColor = { pageColor = it },
                onPickFiles = { callback, intent -> pickFiles(callback, intent) },
                onTakePhoto = { callback -> takePhoto(callback) },
                onAsk = { permissions, then -> ask(permissions, then) },
                onFullScreen = { fullScreen = it },
            ).apply {
                attachShare(this, server.origin)
                attachHost(this, server.origin, page) { message ->
                    when (message) {
                        // Each touch's answer stays with the page's frame; the rest is for the app.
                        is FromPage.Touch -> frame.sideways = message.sideways

                        is FromPage.Hello -> page.named(name).also { heard(message) }

                        else -> heard(message)
                    }
                }
                loadUrl(if (attempt == 0) start else "${server.origin}/")
            }
        }
    DisposableEffect(webView) { onDispose { webView.destroy() } }
    // A server that doesn't answer in time is out of reach, as one that refuses.
    LaunchedEffect(webView) {
        delay(LOAD_MS)
        if (!loaded && problem == null) {
            webView.stopLoading()
            problem = Problem.Unreachable
        }
    }
    var connecting by remember(webView) { mutableStateOf(false) }
    LaunchedEffect(webView) {
        delay(CONNECTING_MS)
        connecting = true
    }
    // Back in reach: the page opens again by itself.
    val reached = state is ServerState.Known
    LaunchedEffect(reached) {
        if (reached && problem == Problem.Unreachable) {
            problem = null
            attempt++
        }
    }
    // Known to be out of reach: said at once, rather than after the wait; a retry tries anyway.
    val shown = problem ?: Problem.Unreachable.takeIf { attempt == 0 && !loaded && state == ServerState.Unreachable }
    // Renamed on the phone: the page shows the new name.
    LaunchedEffect(server.name, page) { page.named(server.name) }
    // The page's theme may have changed while the app was away. Leaving it saves cookies to disk: the WebView
    // writes them only now and then, and a paired device's sign-in is a cookie the app must not lose.
    LifecycleResumeEffect(webView) {
        readPageColor(webView) { pageColor = it }
        onPauseOrDispose { CookieManager.getInstance().flush() }
    }
    // Only the page on screen runs as shown: one kept behind it, or every page while the app is away, is paused
    // (hidden to itself, so it doesn't tell its server the person is looking, and its animations stop).
    val started =
        LocalLifecycleOwner.current.lifecycle
            .currentStateAsState()
            .value
            .isAtLeast(Lifecycle.State.STARTED)
    LaunchedEffect(webView, visible, started) { if (visible && started) webView.onResume() else webView.onPause() }
    // Away from the screen, no page's JavaScript timers run at all (they are shared by every page).
    LifecycleStartEffect(webView) {
        webView.resumeTimers()
        // Only when the app goes: a page closed while it is on screen leaves the others running.
        onStopOrDispose { if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) webView.pauseTimers() }
    }
    // Asked to show one of the page's screens (from all servers): the page opens it itself, or loads it when it can't be asked.
    LaunchedEffect(go, webView) {
        val route = go ?: return@LaunchedEffect
        if (!page.open(route)) webView.loadUrl("${server.origin}/$route")
        onGone()
    }
    // Something shared from another app: given to the page once it has said hello (it may still be loading).
    LaunchedEffect(share, page) {
        val text = share ?: return@LaunchedEffect
        repeat(50) {
            if (page.share(text)) return@LaunchedEffect onShared()
            delay(200)
        }
    }
    // Back goes back in the page until its home; from there it goes to all servers, not through every page before.
    BackHandler(enabled = visible) {
        fullScreen?.let { return@BackHandler it.second.onCustomViewHidden() }
        if (shown == null && loaded && !atHome && webView.canGoBack()) webView.goBack() else onClose()
    }

    val background = pageColor?.let(::Color) ?: MaterialTheme.colorScheme.background
    if (visible) SystemBarIcons(background)
    Surface(Modifier.fillMaxSize(), color = background) {
        Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
            // A view is made once per WebView: switching servers or retrying makes a new WebView, and without
            // the key the screen would keep the old one, which is destroyed, and look frozen.
            key(webView) {
                AndroidView(
                    factory = {
                        (webView.parent as? android.view.ViewGroup)?.removeView(webView)
                        (frame.parent as? android.view.ViewGroup)?.removeView(frame)
                        frame.apply { addView(webView) }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            when {
                shown != null -> {
                    ProblemScreen(server.name, shown, onRetry = {
                        problem = null
                        attempt++
                    }, onClose = onClose)
                }

                !loaded && connecting -> {
                    Connecting(server.name, onClose)
                }
            }
        }
        fullScreen?.let { (view, _) -> FullScreen(view) }
    }
}

/** [view] over the whole screen, edge to edge, with the system bars hidden until a swipe shows them. */
@Composable
private fun FullScreen(view: View) {
    val window = LocalActivity.current?.window
    DisposableEffect(view, window) {
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { bars?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    key(view) {
        AndroidView(
            factory = { view.apply { (parent as? ViewGroup)?.removeView(this) } },
            modifier = Modifier.fillMaxSize().background(Color.Black),
        )
    }
}

/** A page on its way: said quietly, with the way back, so a slow server never shows an empty screen. */
@Composable
private fun Connecting(
    name: String,
    onClose: () -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.connecting_title, name), style = MaterialTheme.typography.titleMedium)
            Row {
                TextButton(
                    onClick = onClose,
                    contentPadding = PaddingValues(end = 20.dp),
                ) { Text(stringResource(R.string.back_to_servers)) }
            }
        }
    }
}

@Composable
private fun ProblemScreen(
    name: String,
    problem: Problem,
    onRetry: () -> Unit,
    onClose: () -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val title = if (problem == Problem.Stopped) R.string.stopped_title else R.string.unreachable_title
            val body =
                when (problem) {
                    Problem.Unreachable -> R.string.unreachable_body
                    Problem.Untrusted -> R.string.untrusted_body
                    Problem.Stopped -> R.string.stopped_body
                }
            Text(stringResource(title, name), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row {
                TextButton(onClick = onRetry, contentPadding = PaddingValues(end = 20.dp)) { Text(stringResource(R.string.retry)) }
                TextButton(
                    onClick = onClose,
                    contentPadding = PaddingValues(end = 20.dp),
                ) { Text(stringResource(R.string.back_to_servers)) }
            }
        }
    }
}

// PiSpark is a JavaScript app; the WebView opens only the server's own origin (navigationFor), never files.
@SuppressLint("SetJavaScriptEnabled")
private fun serverWebView(
    context: Context,
    origin: String,
    onProblem: (Problem) -> Unit,
    onLoaded: () -> Unit,
    onPageColor: (Int) -> Unit,
    onPickFiles: (ValueCallback<Array<Uri>>, Intent) -> Boolean,
    onTakePhoto: (ValueCallback<Array<Uri>>) -> Boolean,
    onAsk: (Array<String>, () -> Unit) -> Unit,
    onFullScreen: (Pair<View, WebChromeClient.CustomViewCallback>?) -> Unit,
): WebView =
    WebView(context).apply {
        // Without a fixed size the page's viewport units (PiSpark's 100dvh) measure 0 and nothing shows.
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            // A page's new tab or window (window.open, a link to _blank) comes to onCreateWindow, which opens it.
            setSupportMultipleWindows(true)
            setGeolocationEnabled(true)
            // Lets PiSpark's web UI tell it runs in this app, without any change to PiSpark today.
            userAgentString = "$userAgentString PiSparkAndroid/${BuildConfig.VERSION_NAME}"
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
        webViewClient = ServerClient(origin, onProblem, onLoaded, onPageColor)
        val page = this
        val has = { permission: String -> context.has(permission) }
        webChromeClient =
            object : WebChromeClient() {
                // The one new window waiting for its address; a newer one replaces it.
                private var opening: WebView? = null

                private fun close(window: WebView) {
                    if (opening == window) opening = null
                    window.destroy()
                }

                override fun onShowFileChooser(
                    view: WebView,
                    callback: ValueCallback<Array<Uri>>,
                    params: FileChooserParams,
                ) = if (params.isCaptureEnabled && params.acceptTypes.any { it.startsWith("image/") }) {
                    onTakePhoto(callback)
                } else {
                    onPickFiles(
                        callback,
                        // WebView's own intent leaves out "several" even when the page asks for it.
                        params.createIntent().apply {
                            if (params.mode == FileChooserParams.MODE_OPEN_MULTIPLE) putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                        },
                    )
                }

                override fun onPermissionRequest(request: PermissionRequest) {
                    val grantable = grantableFor(request.origin.toString(), origin, request.resources)
                    if (grantable.isEmpty()) return request.deny()
                    onAsk(permissionsFor(grantable)) {
                        val allowed = grantable.filter { permissionsFor(arrayOf(it)).all(has) }
                        if (allowed.isEmpty()) request.deny() else request.grant(allowed.toTypedArray())
                    }
                }

                override fun onGeolocationPermissionsShowPrompt(
                    asking: String,
                    callback: GeolocationPermissions.Callback,
                ) {
                    if (!isOwnPage(asking, origin)) return callback.invoke(asking, false, false)
                    onAsk(LOCATION) { callback.invoke(asking, LOCATION.any(has), false) }
                }

                override fun onShowCustomView(
                    view: View,
                    callback: CustomViewCallback,
                ) = onFullScreen(view to callback)

                override fun onHideCustomView() = onFullScreen(null)

                // A new tab, as a browser would open it, but only on a tap: an empty window catches its first
                // address, which then opens as any link does (the server's own in the page, the rest outside).
                override fun onCreateWindow(
                    view: WebView,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: Message,
                ): Boolean {
                    if (!isUserGesture) return false
                    opening?.let(::close)
                    val window = WebView(view.context)
                    window.webViewClient =
                        object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView,
                                request: WebResourceRequest,
                            ): Boolean {
                                val url = request.url.toString()
                                when (navigationFor(url, origin)) {
                                    Navigation.InApp -> page.loadUrl(url)
                                    Navigation.Outside -> openOutside(context, url)
                                    Navigation.Blocked -> Unit
                                }
                                window.post { close(window) }
                                return true
                            }

                            override fun onRenderProcessGone(
                                view: WebView,
                                detail: RenderProcessGoneDetail,
                            ): Boolean {
                                close(window)
                                return true
                            }
                        }
                    window.webChromeClient =
                        object : WebChromeClient() {
                            override fun onCloseWindow(closed: WebView) {
                                close(closed)
                            }
                        }
                    opening = window
                    (resultMsg.obj as WebView.WebViewTransport).webView = window
                    resultMsg.sendToTarget()
                    return true
                }
            }
        setDownloadListener { url, userAgent, disposition, mime, _ ->
            if (navigationFor(url, origin) == Navigation.InApp) download(context, url, userAgent, disposition, mime)
        }
    }

private fun Context.has(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

private class ServerClient(
    private val origin: String,
    private val onProblem: (Problem) -> Unit,
    private val onLoaded: () -> Unit,
    private val onPageColor: (Int) -> Unit,
) : WebViewClient() {
    /** The page now loading failed: its finishing is the browser's error page, not the server's. */
    private var failed = false

    override fun onPageStarted(
        view: WebView,
        url: String,
        favicon: Bitmap?,
    ) {
        failed = false
    }

    override fun onPageFinished(
        view: WebView,
        url: String,
    ) {
        if (!failed) onLoaded()
        // Pairing sets the sign-in cookie; keep it on disk at once rather than whenever the WebView gets to it.
        CookieManager.getInstance().flush()
        readPageColor(view, onPageColor)
    }

    override fun shouldOverrideUrlLoading(
        view: WebView,
        request: WebResourceRequest,
    ): Boolean {
        val url = request.url.toString()
        return when (navigationFor(url, origin)) {
            Navigation.InApp -> {
                false
            }

            Navigation.Outside -> {
                openOutside(view.context, url)
                true
            }

            Navigation.Blocked -> {
                true
            }
        }
    }

    override fun onReceivedError(
        view: WebView,
        request: WebResourceRequest,
        error: WebResourceError,
    ) {
        if (request.isForMainFrame) fail(Problem.Unreachable)
    }

    // The server's page itself answered with an error (a proxy in front of a stopped server says 502).
    override fun onReceivedHttpError(
        view: WebView,
        request: WebResourceRequest,
        response: WebResourceResponse,
    ) {
        if (request.isForMainFrame && pageMissing(response.statusCode)) fail(Problem.Unreachable)
    }

    private fun fail(problem: Problem) {
        failed = true
        onProblem(problem)
    }

    // A certificate the phone doesn't trust is refused, never accepted on the person's behalf.
    @SuppressLint("WebViewClientOnReceivedSslError")
    override fun onReceivedSslError(
        view: WebView,
        handler: SslErrorHandler,
        error: SslError,
    ) {
        handler.cancel()
        fail(Problem.Untrusted)
    }

    override fun onRenderProcessGone(
        view: WebView,
        detail: RenderProcessGoneDetail,
    ): Boolean {
        fail(Problem.Stopped)
        return true
    }
}

/** Whether an answer for the page itself means its server isn't there: not found, or a server error. */
fun pageMissing(status: Int) = status == 404 || status >= 500

private fun readPageColor(
    view: WebView,
    onColor: (Int) -> Unit,
) = view.evaluateJavascript(PAGE_BACKGROUND_SCRIPT) { result -> parsePageColor(result)?.let(onColor) }

private fun openOutside(
    context: Context,
    url: String,
) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE))
    } catch (_: ActivityNotFoundException) {
        // Nothing on the phone opens it: the link does nothing, as in a browser.
    }
}

/** Saves a file from the server to Downloads, signed in as the page is (its cookie goes only to its own origin). */
private fun download(
    context: Context,
    url: String,
    userAgent: String,
    disposition: String?,
    mime: String?,
) {
    val name = URLUtil.guessFileName(url, disposition, mime)
    val request =
        DownloadManager
            .Request(url.toUri())
            .addRequestHeader("User-Agent", userAgent)
            .setMimeType(mime)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
    CookieManager.getInstance().getCookie(url)?.let { request.addRequestHeader("Cookie", it) }
    context.getSystemService(DownloadManager::class.java).enqueue(request)
    Toast.makeText(context, context.getString(R.string.download_started, name), Toast.LENGTH_SHORT).show()
}

/** A new file for the camera to write, in the app's cache; earlier photos are already sent, so they go. */
private fun newPhoto(context: Context): Uri {
    val folder = java.io.File(context.cacheDir, "camera").apply { mkdirs() }
    folder.listFiles()?.forEach { it.delete() }
    val file = java.io.File(folder, "photo-${System.currentTimeMillis()}.jpg")
    return androidx.core.content.FileProvider
        .getUriForFile(context, "${context.packageName}.files", file)
}

/** What the person picked: several files come as a list (`clipData`), which WebView's own reading misses. */
private fun chosenFiles(
    resultCode: Int,
    data: Intent?,
): Array<Uri>? {
    val clip = data?.clipData
    if (resultCode != android.app.Activity.RESULT_OK || clip == null) return WebChromeClient.FileChooserParams.parseResult(resultCode, data)
    return Array(clip.itemCount) { clip.getItemAt(it).uri }
}
