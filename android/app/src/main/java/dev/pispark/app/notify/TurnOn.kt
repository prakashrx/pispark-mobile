package dev.pispark.app.notify

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import dev.pispark.app.store

/**
 * Turning notifications on: Android's notification permission, then, once given, the connection starts and
 * Android is asked to leave the app alone to save battery. Refused, nothing turns on.
 */
@Composable
fun rememberTurnOn(): () -> Unit {
    val context = LocalContext.current
    val ask =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            context.store.setNotify { it.copy(offered = true, on = granted) }
            if (!granted) return@rememberLauncherForActivityResult
            startNotifications(context)
            if (!batteryAllowed(context)) askBattery(context)
        }
    return {
        // Before Android 13 notifications need no permission.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            context.store.setNotify { it.copy(offered = true, on = true) }
            startNotifications(context)
            if (!batteryAllowed(context)) askBattery(context)
        }
    }
}
