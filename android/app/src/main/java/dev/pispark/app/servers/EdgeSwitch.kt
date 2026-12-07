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

/**
 * Switching servers by dragging a thin handle on either edge: the next server's page slides in under the
 * finger, and past halfway the app goes there. [offset] is how far the page on screen has moved (negative:
 * towards the next server, positive: towards the previous one); the ends wrap.
 */
class EdgeSwitch {
    val offset = Animatable(0f)
    var width by mutableIntStateOf(0)

    /** Which way the page is going: 1 to the next server, -1 to the previous, 0 at rest. */
    val direction get() = -offset.value.sign.toInt()

    /** Where a server's page sits while dragging: the one on screen moves with the finger, the neighbour follows it in. */
    fun shift(neighbour: Boolean): Float = if (neighbour) offset.value + direction * width else offset.value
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
        var crossed by remember { mutableIntStateOf(0) }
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
                        onDragEnd = {
                            val width = switch.width.toFloat()
                            scope.launch {
                                if (abs(switch.offset.value) > width / 2) {
                                    switch.offset.animateTo(-direction * width, tween(160))
                                    onSwitch(target)
                                    switch.offset.snapTo(0f)
                                } else {
                                    switch.offset.animateTo(0f, tween(200))
                                }
                            }
                            crossed = 0
                        },
                        onDragCancel = { scope.launch { switch.offset.animateTo(0f) } },
                    ) { change, amount ->
                        change.consume()
                        val width = switch.width.toFloat()
                        // The right handle only pulls towards the next server, the left only towards the previous.
                        val next =
                            (switch.offset.value + amount).let {
                                if (direction >
                                    0
                                ) {
                                    it.coerceIn(-width, 0f)
                                } else {
                                    it.coerceIn(0f, width)
                                }
                            }
                        val past = if (abs(next) > width / 2) 1 else 0
                        if (past != crossed) {
                            crossed = past
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        scope.launch { switch.offset.snapTo(next) }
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
