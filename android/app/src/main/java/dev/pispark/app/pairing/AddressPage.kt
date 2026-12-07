package dev.pispark.app.pairing

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.pispark.app.BuildConfig
import dev.pispark.app.R
import dev.pispark.app.servers.Address
import dev.pispark.app.servers.parseAddress
import dev.pispark.app.ui.Signal
import dev.pispark.app.ui.SystemBarIcons
import dev.pispark.app.ui.TopBar

/**
 * Adding a server by its address, or a pasted pairing link: one field. A pairing link pairs as a scanned code
 * does ([onPairing]); an address opens the server, whose own pairing page asks for the code when this phone
 * isn't paired yet. The server brings its own name.
 */
@Composable
fun AddressPage(
    onOpen: (Address) -> Unit,
    onPairing: (PairingLink) -> Unit,
    onBack: () -> Unit,
) {
    val field = rememberTextFieldState()
    val input = field.text.toString()
    var invalid by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BackHandler(onBack = onBack)
    val submit = {
        val link = parsePairingLink(input, BuildConfig.LOOPBACK_HTTP)
        val address = parseAddress(input, BuildConfig.LOOPBACK_HTTP)
        when {
            link != null -> onPairing(link)
            address != null -> onOpen(address)
            else -> invalid = true
        }
    }
    SystemBarIcons(MaterialTheme.colorScheme.background)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
            TopBar(stringResource(R.string.add_server), onBack = onBack)
            Column(Modifier.padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.server_address),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val line = if (invalid) Signal.failed else MaterialTheme.colorScheme.primary
                LaunchedEffect(field) { snapshotFlow { field.text }.collect { invalid = false } }
                BasicTextField(
                    state = field,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go,
                            autoCorrectEnabled = false,
                        ),
                    onKeyboardAction = { submit() },
                    decorator = { inner ->
                        Column {
                            Box(Modifier.padding(vertical = 12.dp)) {
                                if (input.isEmpty()) {
                                    Text(
                                        stringResource(R.string.server_address_hint),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.outline,
                                    )
                                }
                                inner()
                            }
                            HorizontalDivider(thickness = 1.5.dp, color = line)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(if (invalid) R.string.server_address_invalid else R.string.server_address_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (invalid) Signal.failed else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = submit, enabled = input.isNotBlank(), contentPadding = PaddingValues(vertical = 8.dp)) {
                    Text(stringResource(R.string.continue_on))
                }
            }
        }
    }
}
