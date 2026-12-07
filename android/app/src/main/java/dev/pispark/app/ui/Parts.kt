package dev.pispark.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.pispark.app.R

/** PiSpark's mark on its dusk tile. */
@Composable
fun Mark(size: Dp = 28.dp) {
    Image(painterResource(R.drawable.pispark_mark), contentDescription = null, modifier = Modifier.size(size))
}

/** A quiet icon action: the icon in the muted text colour, with its label for screen readers. */
@Composable
fun IconAction(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    IconButton(onClick = onClick) { Icon(painterResource(icon), label, tint = tint, modifier = Modifier.size(22.dp)) }
}

/** A page's top bar: back and the page's title, or whatever [content] puts there. */
@Composable
fun TopBar(
    title: String? = null,
    onBack: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit = {},
) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        onBack?.let { IconAction(R.drawable.ic_back, stringResource(R.string.back), it, MaterialTheme.colorScheme.onSurface) }
        title?.let {
            Text(it, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = if (onBack == null) 16.dp else 4.dp))
        }
        content()
    }
}

/** A small muted label over a group of rows. */
@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    end: String? = null,
) {
    Row(modifier.fillMaxWidth().padding(top = 22.dp, bottom = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        end?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** A flat row with a hairline under it: an icon, words, and a chevron when it goes somewhere. */
@Composable
fun ActionRow(
    @DrawableRes icon: Int,
    text: String,
    onClick: () -> Unit,
    muted: Boolean = false,
    line: Boolean = true,
) {
    val color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    Box {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(painterResource(icon), null, tint = color, modifier = Modifier.size(22.dp))
            Text(text, style = MaterialTheme.typography.bodyLarge, color = color, modifier = Modifier.weight(1f))
            Icon(painterResource(R.drawable.ic_chevron), null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(18.dp))
        }
        if (line) HorizontalDivider(Modifier.align(Alignment.BottomStart), color = MaterialTheme.colorScheme.outlineVariant)
    }
}
