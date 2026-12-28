package no.kasseth.ttlauncher.feature.maps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.net.URLEncoder
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.DestinationConfig
import no.kasseth.ttlauncher.feature.home.LauncherButton

const val DESTINATION_NAME_MAX = 24
const val DESTINATION_ADDRESS_MAX = 120

private fun encode(text: String) = URLEncoder.encode(text.trim(), "UTF-8").replace("+", "%20")

/** Starts driving directions in Google Maps. */
fun navigationUri(address: String) = "google.navigation:q=${encode(address)}&mode=d"

/**
 * Driving directions in Google Maps to the place itself, so it does not look the address up again. A
 * Google place goes by its place ID, with its position while that may still be used, else its label,
 * since Maps URLs need a destination beside the ID.
 */
fun navigationUri(place: Place, now: Long = System.currentTimeMillis()): String {
    val placeId = place.placeId
    if (placeId != null && isPlaceId(placeId)) {
        val destination = place.positionAt(now)?.let { (lat, lon) -> "$lat,$lon" } ?: encode(place.name)
        return "https://www.google.com/maps/dir/?api=1&destination=$destination" +
            "&destination_place_id=$placeId&travelmode=driving&dir_action=navigate"
    }
    return if (place.lat != null && place.lon != null) {
        "google.navigation:q=${place.lat},${place.lon}&mode=d"
    } else {
        navigationUri(place.address)
    }
}

/** Shows the place in any map app, for when Google Maps is missing. */
fun searchUri(address: String) = "geo:0,0?q=${encode(address)}"

/** [place] in any map app: its position while that may be used, else what it is called or its address. */
fun searchUri(place: Place, now: Long = System.currentTimeMillis()): String =
    if (place.fromGoogle) {
        place.positionAt(now)?.let { (lat, lon) -> "geo:$lat,$lon" } ?: searchUri(place.name)
    } else {
        searchUri(place.address)
    }

/** The name to show, which is the address when no name was given. */
fun destinationOf(name: String, address: String) =
    DestinationConfig(name.trim().ifEmpty { address.trim() }, address.trim())

/** One tap starts directions; [config] is null until an address is set. */
@Composable
fun DestinationWidget(config: DestinationConfig?) {
    Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(if (config == null) R.string.widget_destination else R.string.destination_directions_to),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                config?.name ?: stringResource(R.string.destination_none),
                style = if (config == null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                fontWeight = if (config == null) null else FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Sets a destination. Keep it at the top of the screen, so the keyboard does not cover it. */
@Composable
fun DestinationEditor(config: DestinationConfig?, onSave: (DestinationConfig) -> Unit, onCancel: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(config?.name.orEmpty()) }
    var address by rememberSaveable { mutableStateOf(config?.address.orEmpty()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val valid = address.isNotBlank()
    val save = { if (valid) onSave(destinationOf(name, address)) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= DESTINATION_NAME_MAX) name = it },
                modifier = Modifier.weight(1f),
                label = { Text(stringResource(R.string.destination_name)) },
                textStyle = MaterialTheme.typography.titleLarge,
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            )
            OutlinedTextField(
                value = address,
                onValueChange = { if (it.length <= DESTINATION_ADDRESS_MAX) address = it },
                modifier = Modifier.weight(2f).focusRequester(focus),
                label = { Text(stringResource(R.string.destination_address)) },
                textStyle = MaterialTheme.typography.titleLarge,
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
            )
            LauncherButton(stringResource(R.string.action_cancel), onCancel)
            LauncherButton(stringResource(R.string.action_save), save, enabled = valid)
        }
        Text(
            stringResource(R.string.destination_hint),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
