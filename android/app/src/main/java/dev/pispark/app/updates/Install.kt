package dev.pispark.app.updates

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import dev.pispark.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** How an update is going: downloading (with how far), handed to Android to install, or failed. */
sealed interface Updating {
    data class Downloading(
        val percent: Int,
    ) : Updating

    data object Installing : Updating

    data object Failed : Updating
}

/**
 * Downloads the release's APK and hands it to Android's installer, which shows its own confirmation. Android
 * installs it only when it carries this app's signing key, so a download can't replace the app with another.
 * The first time, the phone asks the person to let PiSpark install updates; until then this opens that setting.
 */
suspend fun installUpdate(
    context: Context,
    update: Update,
    onState: (Updating) -> Unit,
) {
    if (!update.download.endsWith(".apk")) {
        context.startActivity(Intent(Intent.ACTION_VIEW, update.download.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return
    }
    if (!context.packageManager.canRequestPackageInstalls()) {
        val settings = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())
        context.startActivity(settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return
    }
    onState(Updating.Downloading(0))
    // GitHub's download link is a short-lived redirect: a failed try gets a fresh one.
    val into = File(context.cacheDir, "update.apk")
    val apk =
        download(update.download, into) { onState(Updating.Downloading(it)) }
            ?: download(update.download, into) { onState(Updating.Downloading(it)) }
    if (apk == null) return onState(Updating.Failed)
    val installed = withContext(Dispatchers.IO) { runCatching { commit(context, apk) }.isSuccess }
    onState(if (installed) Updating.Installing else Updating.Failed)
}

private suspend fun download(
    url: String,
    into: File,
    onPercent: (Int) -> Unit,
): File? =
    withContext(Dispatchers.IO) {
        runCatching {
            // GitHub answers the asset's address with a redirect to its download host; both are HTTPS.
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 15_000
                connection.readTimeout = 30_000
                if (connection.responseCode != 200) return@runCatching null
                val total = connection.contentLengthLong
                var done = 0L
                var shown = -1
                connection.inputStream.use { input ->
                    into.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            done += read
                            val percent = if (total > 0) (done * 100 / total).toInt() else 0
                            if (percent != shown) {
                                shown = percent
                                withContext(Dispatchers.Main) { onPercent(percent) }
                            }
                        }
                    }
                }
                into
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

private fun commit(
    context: Context,
    apk: File,
) {
    val installer = context.packageManager.packageInstaller
    val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
    params.setAppPackageName(context.packageName)
    val id = installer.createSession(params)
    installer.openSession(id).use { session ->
        session.openWrite("pispark.apk", 0, apk.length()).use { output -> apk.inputStream().use { it.copyTo(output) } }
        val done = Intent(context, InstallResult::class.java)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        session.commit(PendingIntent.getBroadcast(context, id, done, flags).intentSender)
    }
}

/**
 * Android's answers about the install: first that it needs the person's yes (this shows its confirmation),
 * then how it went. A refused or failed install says so; a successful one restarts the app on its own.
 */
class InstallResult : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)?.let {
                    context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }

            PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> {}

            else -> {
                Toast.makeText(context, R.string.update_not_installed, Toast.LENGTH_LONG).show()
            }
        }
    }
}
