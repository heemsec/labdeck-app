package dev.heems.labdeck.widget

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.heems.labdeck.AppContainer
import dev.heems.labdeck.security.SecretBox
import kotlinx.coroutines.launch

fun setTileEnabled(context: Context, service: Class<*>, enabled: Boolean) {
    context.packageManager.setComponentEnabledSetting(
        ComponentName(context, service),
        if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
        PackageManager.DONT_KILL_APP,
    )
}

@Composable
fun TileSetup(container: AppContainer) {
    val settings by container.settings.flow.collectAsState(initial = container.settings.readNow())
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    var mac by remember(settings.wakeMac) { mutableStateOf(settings.wakeMac) }
    var broadcast by remember(settings.wakeBroadcast) { mutableStateOf(settings.wakeBroadcast) }
    var port by remember(settings.wakePort) { mutableStateOf(settings.wakePort.toString()) }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var minutes by remember(settings.adguardPauseMinutes) { mutableStateOf(settings.adguardPauseMinutes) }
    val services by container.repository.services.collectAsState(initial = emptyList())
    val adguard = services.firstOrNull { it.integration == "ADGUARD" || it.iconKey == "adguard-home" }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Text("Wake a device")
        OutlinedTextField(mac, { mac = it }, label = { Text("MAC") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(broadcast, { broadcast = it }, label = { Text("Broadcast address") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(port, { port = it }, label = { Text("Port") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            val problem = validateWake(mac, broadcast, port)
            if (problem != null) return@Button
            scope.launch {
                container.settings.setWake(adguard?.name ?: "Device", mac, broadcast, port.toInt())
                setTileEnabled(context, WakeTileService::class.java, true)
            }
        }) { Text("Save wake tile") }
        Text("Pause ad blocker")
        if (adguard == null) {
            Text("Add an AdGuard Home service first.")
        } else {
            listOf(10, 30, 60).forEach { choice ->
                FilterChip(selected = minutes == choice, onClick = { minutes = choice }, label = { Text("$choice min") })
            }
            OutlinedTextField(user, { user = it }, label = { Text("Username") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(pass, { pass = it }, label = { Text("Password") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = {
                if (user.isBlank() || pass.isBlank()) return@Button
                scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    container.secrets.put(SecretBox.ADGUARD, "$user\n$pass")
                    container.settings.setAdGuard(adguard.id, minutes)
                    setTileEnabled(context, PauseTileService::class.java, true)
                }
            }) { Text("Save pause tile") }
        }
    }
}
