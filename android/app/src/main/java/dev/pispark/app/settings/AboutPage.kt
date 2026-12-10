package dev.pispark.app.settings

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import dev.pispark.app.BuildConfig
import dev.pispark.app.R
import dev.pispark.app.ui.Mark
import dev.pispark.app.ui.SectionLabel
import dev.pispark.app.ui.SystemBarIcons
import dev.pispark.app.ui.TopBar
import dev.pispark.app.updates.Update
import dev.pispark.app.updates.Updating

private const val REPO = "https://github.com/prakashrx/pispark-mobile"

/**
 * About the app: which version this is, the newest release ([latest]) with what's new in it, and the update
 * itself when it is newer ([newer]): one quiet action, then how the download and install are going.
 */
@Composable
fun AboutPage(
    latest: Update?,
    newer: Boolean,
    updating: Updating?,
    onUpdate: (Update) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    SystemBarIcons(MaterialTheme.colorScheme.background)
    val context = LocalContext.current
    val open = { url: String -> context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
            TopBar(stringResource(R.string.about_title), onBack = onBack)
            Column(Modifier.padding(horizontal = 20.dp).verticalScroll(rememberScrollState())) {
                Column(
                    Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Mark(64.dp)
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                latest?.let { release ->
                    SectionLabel(stringResource(R.string.about_update))
                    if (newer) {
                        SettingRow(
                            stringResource(R.string.about_ready, release.version),
                            R.drawable.ic_download,
                            stringResource(R.string.about_whats_new).takeIf { release.notes.isNotEmpty() },
                        )
                    } else {
                        SettingRow(
                            stringResource(R.string.about_up_to_date),
                            R.drawable.ic_check,
                            stringResource(R.string.about_new_in, release.version).takeIf { release.notes.isNotEmpty() },
                        )
                    }
                    Notes(release.notes)
                    if (newer) Progress(release, updating, onUpdate)
                }
                SectionLabel(stringResource(R.string.about_more))
                SettingRow(stringResource(R.string.about_earlier), detail = stringResource(R.string.about_earlier_detail), onClick = {
                    open("$REPO/releases")
                })
                SettingRow(stringResource(R.string.about_source), detail = REPO.removePrefix("https://"), onClick = { open(REPO) })
                SettingRow(stringResource(R.string.about_licences), onClick = { open("$REPO#license") })
            }
        }
    }
}

/** What's new, one line each, under the row it belongs to. */
@Composable
private fun Notes(notes: List<String>) {
    Column(Modifier.padding(start = TEXT_START, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        notes.forEach { line ->
            Row {
                Text("•", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(line, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 10.dp))
            }
        }
    }
}

/** The update's one action, then how it goes: a bar while it downloads, a moving one while Android installs it. */
@Composable
private fun Progress(
    release: Update,
    updating: Updating?,
    onUpdate: (Update) -> Unit,
) {
    Column(Modifier.padding(start = TEXT_START, top = 8.dp, bottom = 8.dp)) {
        when (updating) {
            null, Updating.Failed -> {
                if (updating == Updating.Failed) {
                    Text(
                        stringResource(R.string.update_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // Its words line up with the rows' words above it.
                TextButton(onClick = { onUpdate(release) }, contentPadding = PaddingValues(vertical = 8.dp)) {
                    Text(stringResource(if (updating == null) R.string.update else R.string.retry))
                }
            }

            is Updating.Downloading -> {
                LinearProgressIndicator(progress = { updating.percent / 100f }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                Text(
                    stringResource(R.string.update_downloading, updating.percent),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Updating.Installing -> {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
                Text(
                    stringResource(R.string.update_installing),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
