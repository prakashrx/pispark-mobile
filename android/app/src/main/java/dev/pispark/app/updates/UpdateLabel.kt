package dev.pispark.app.updates

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.pispark.app.R

/** What the update action says: the version to update to, then how the update is going. */
@Composable
fun updateLabel(
    update: Update,
    updating: Updating?,
): String =
    when (updating) {
        null -> stringResource(R.string.update_to, update.version)
        is Updating.Downloading -> stringResource(R.string.update_downloading, updating.percent)
        Updating.Installing -> stringResource(R.string.update_installing)
        Updating.Failed -> stringResource(R.string.update_failed)
    }
