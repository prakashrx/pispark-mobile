package dev.pispark.app.notify

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.core.net.toUri
import dev.pispark.app.store

/** How often the app makes sure the connection is still there, should Android have stopped it. */
private const val CHECK_MS = 15 * 60_000L

/** Starts the connection to the servers, and the check every 15 minutes that brings it back if it is stopped. */
fun startNotifications(context: Context) {
    val alarms = context.getSystemService(AlarmManager::class.java)
    alarms.setInexactRepeating(
        AlarmManager.ELAPSED_REALTIME,
        SystemClock.elapsedRealtime() + CHECK_MS,
        CHECK_MS,
        check(context),
    )
    // Android may refuse a start from the background; the next check tries again.
    try {
        context.startForegroundService(Intent(context, NotifyService::class.java))
    } catch (_: IllegalStateException) {
        // Not allowed from the background just now.
    }
}

/** Stops the connection and its check; the service takes its notifications with it. */
fun stopNotifications(context: Context) {
    context.getSystemService(AlarmManager::class.java).cancel(check(context))
    context.stopService(Intent(context, NotifyService::class.java))
}

/** Whether Android leaves the app alone to save battery, so it stays connected. */
fun batteryAllowed(context: Context) =
    context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

/**
 * Android's own question: may PiSpark always run in the background? Play's policy limits this question to
 * some apps; this one isn't on Play, and staying connected is how its notifications work without a push service.
 */
@SuppressLint("BatteryLife")
fun askBattery(context: Context) {
    val ask = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:${context.packageName}".toUri())
    try {
        context.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // A phone without the question: the setting stays offered.
    }
}

private const val CHECK = "dev.pispark.app.CHECK"

private fun check(context: Context) =
    PendingIntent.getBroadcast(context, 0, Intent(context, Wake::class.java).setAction(CHECK), PendingIntent.FLAG_IMMUTABLE)

/** After the phone starts, after an update, and every 15 minutes: notifications that are on are kept going. */
class Wake : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val known = intent.action in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, CHECK)
        if (known && context.store.saved.value.notify.on) startNotifications(context)
    }
}
