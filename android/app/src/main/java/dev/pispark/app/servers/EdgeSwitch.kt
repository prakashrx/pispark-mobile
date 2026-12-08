package dev.pispark.app.servers

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.pispark.app.R
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/** How far a page moves before letting go takes the app to the next server. */
private const val PAST = 1 / 3f

/**
 * Switching servers with a sideways drag, anywhere on a page that says where it scrolls sideways itself, or
 * on a thin handle on either edge for a PiSpark from before: the next server's page slides in under the
 * finger, and past a third of the way the app goes there. [offset] is how far the page on screen has moved (negative:
 * towards the next server, positive: towards the previous one); the ends wrap.
 */
class EdgeSwitch {
    val offset = Animatable(0f)
    var width by mutableIntStateOf(0)

    /** Which way the page is going: 1 to the next server, -1 to the previous, 0 at rest. */
    val direction get() = -offset.value.sign.toInt()

    /** Where a server's page sits while dragging: the one on screen moves with the finger, the neighbour follows it in. */
    fun shift(neighbour: Boolean): Float = if (neighbour) offset.value + direction * width else offset.value

    private var past = false

    /** Moves the page by [amount], kept within [range]; true when that crossed the point of no return, either way (for a tick). */
    suspend fun moveBy(
        amount: Float,
        range: ClosedFloatingPointRange<Float> = -width.toFloat()..width.toFloat(),
    ): Boolean {
        val next = (offset.value + amount).coerceIn(range)
        offset.snapTo(next)
        val now = abs(next) > width * PAST
        val crossed = now != past
        past = now
        return crossed
    }

    /** Lets go: past a third of the way (or less, [flung]) the app goes on to the server the page was moving towards; otherwise it springs back. */
    suspend fun release(
        flung: Boolean = false,
        onSwitch: (direction: Int) -> Unit,
    ) {
        past = false
        val going = direction
        // A quick flick goes on from a short way across; a slow drag needs a third of it.
        if (abs(offset.value) > width * (if (flung) PAST / 3 else PAST) && going != 0) {
            offset.animateTo(-going * width.toFloat(), tween(160))
            onSwitch(going)
            offset.snapTo(0f)
        } else {
            offset.animateTo(0f, tween(200))
        }
    }
}

/** The two handles, over the page. Each reserves its short stretch of the edge from Android's Back gesture. */
@Composable
fun BoxScope.EdgeHandles(
    switch: EdgeSwitch,
    servers: List<Server>,
    current: Int,
    onSwitch: (Server) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    fun neighbour(direction: Int) = servers[(current + direction).mod(servers.size)]

    @Composable
    fun Handle(direction: Int) {
        val target = neighbour(direction)
        val label = stringResource(if (direction > 0) R.string.server_next else R.string.server_previous, target.name)
        Box(
            Modifier
                .align(if (direction > 0) Alignment.CenterEnd else Alignment.CenterStart)
                .zIndex(2.5f)
                .width(20.dp)
                .height(88.dp)
                .systemGestureExclusion()
                .semantics {
                    contentDescription = label
                    customActions = listOf(CustomAccessibilityAction(label) { onSwitch(target).let { true } })
                }.pointerInput(direction, servers, current) {
                    detectHorizontalDragGestures(
                        onDragEnd = { scope.launch { switch.release { onSwitch(target) } } },
                        onDragCancel = { scope.launch { switch.offset.animateTo(0f) } },
                    ) { change, amount ->
                        change.consume()
                        val width = switch.width.toFloat()
                        // The right handle only pulls towards the next server, the left only towards the previous.
                        val range = if (direction > 0) -width..0f else 0f..width
                        scope.launch { if (switch.moveBy(amount, range)) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
                    }
                },
            contentAlignment = if (direction > 0) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .padding(horizontal = 3.dp)
                    .size(width = 4.dp, height = 56.dp)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f), RoundedCornerShape(2.dp)),
            )
        }
    }
    Handle(-1)
    Handle(1)
}

/**
 * A server coming in that isn't loaded yet: its name and how it stands, on its own ground, until its page
 * is there.
 */
@Composable
fun ComingIn(
    server: Server,
    state: ServerState?,
    switch: EdgeSwitch,
) {
    val (words, color) = describe(state)
    Box(
        Modifier
            .fillMaxSize()
            .zIndex(1f)
            .graphicsLayer { translationX = switch.shift(neighbour = true) }
            .background(MaterialTheme.colorScheme.background),
        // Its name sits by the edge it comes in from, so it shows from the first moment of the drag.
        contentAlignment = if (switch.direction > 0) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        Column(
            Modifier.padding(horizontal = 32.dp),
            horizontalAlignment = if (switch.direction > 0) Alignment.Start else Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ServerGlyph(server)
            Text(server.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
            Text(words, style = MaterialTheme.typography.bodySmall, color = color ?: MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
