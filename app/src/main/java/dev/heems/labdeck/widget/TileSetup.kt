package dev.heems.labdeck.widget

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.heems.labdeck.AppContainer
import dev.heems.labdeck.security.SecretBox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@Composable
fun TileSetup(container: AppContainer, onPasswordVisible: (Boolean) -> Unit = {}) {
    val settings by container.settings.flow.collectAsState(initial = container.settings.readNow())
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val services by container.repository.services.collectAsState(initial = emptyList())
    val adguards = services.filter { it.integration == "ADGUARD" || it.iconKey == "adguard-home" }
    var selectedAdGuard by rememberSaveable(settings.adguardServiceId) {
        mutableStateOf(settings.adguardServiceId.ifBlank { adguards.firstOrNull()?.id.orEmpty() })
    }
    val devices = decodeWakeDevices(settings.wakeDevices)
    var selectedWake by rememberSaveable(settings.wakeSelected) { mutableStateOf(settings.wakeSelected) }
    var name by rememberSaveable { mutableStateOf("") }
    var mac by rememberSaveable { mutableStateOf("") }
    var broadcast by rememberSaveable { mutableStateOf("") }
    var port by rememberSaveable { mutableStateOf("9") }
    var wakeError by remember { mutableStateOf<String?>(null) }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    androidx.compose.runtime.DisposableEffect(pass.isNotEmpty()) {
        onPasswordVisible(pass.isNotEmpty())
        onDispose { if (pass.isNotEmpty()) onPasswordVisible(false) }
    }
    var minutes by rememberSaveable(settings.adguardPauseMinutes) { mutableStateOf(settings.adguardPauseMinutes) }
    var saved by remember { mutableStateOf<String?>(null) }
    val chosen = adguards.firstOrNull { it.id == selectedAdGuard }
    val savedAllowlist = settings.cleartextHosts.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    val chosenOrigin = chosen?.let { loginOrigin(it.url) }
    var allowHttp by rememberSaveable(chosenOrigin) { mutableStateOf(httpLoginOptedIn(savedAllowlist, chosenOrigin)) }
    val login = chosen?.let { service ->
        cleartextLogin(service.url, pauseLoginAllowlist(savedAllowlist, chosenOrigin, allowHttp), lanAllowed = true)
    } ?: CleartextLogin.Encrypted
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Text("Wake a device")
        if (devices.isEmpty()) Text("Add a device, then pick it.")
        devices.forEach { device ->
            FilterChip(
                selected = selectedWake == device.id,
                onClick = { selectedWake = device.id },
                label = { Text(device.name.ifBlank { device.mac }) },
            )
        }
        OutlinedTextField(name, { name = it }, label = { Text("Device name") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(mac, { mac = it }, label = { Text("MAC") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(broadcast, { broadcast = it }, label = { Text("Broadcast address") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            port,
            { port = it },
            label = { Text("Port") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        wakeError?.let { Text(it) }
        Button(onClick = {
            val problem = validateWake(mac, broadcast, port)
            if (name.isBlank()) {
                wakeError = "Name the device."
                return@Button
            }
            if (problem != null) {
                wakeError = problem
                return@Button
            }
            val added = WakeDevice(UUID.randomUUID().toString(), name.trim(), mac.trim(), broadcast.trim(), port.toInt())
            val next = devices + added
            scope.launch {
                container.settings.setWakeDevices(encodeWakeDevices(next), added.id)
                container.settings.setWake(added.name, added.mac, added.broadcast, added.port)
                setTileEnabled(context, WakeTileService::class.java, true)
                saved = "Wake tile saved for ${added.name}"
                wakeError = null
            }
        }) { Text("Add device") }
        Button(onClick = {
            val device = devices.firstOrNull { it.id == selectedWake }
            if (device == null) {
                wakeError = "Pick a device."
                return@Button
            }
            scope.launch {
                container.settings.setWakeDevices(encodeWakeDevices(devices), device.id)
                container.settings.setWake(device.name, device.mac, device.broadcast, device.port)
                setTileEnabled(context, WakeTileService::class.java, true)
                saved = "Wake tile uses ${device.name}"
            }
        }) { Text("Use selected device") }
        Button(onClick = {
            if (selectedWake.isBlank()) return@Button
            val next = devices.filterNot { it.id == selectedWake }
            scope.launch {
                val selected = next.firstOrNull()?.id.orEmpty()
                container.settings.setWakeDevices(encodeWakeDevices(next), selected)
                setTileEnabled(context, WakeTileService::class.java, next.isNotEmpty())
                saved = "Device removed"
            }
        }) { Text("Remove selected device") }
        Text("Pause ad blocker")
        if (adguards.isEmpty()) {
            Text("Add an AdGuard Home service first.")
        } else {
            adguards.forEach { service ->
                FilterChip(
                    selected = selectedAdGuard == service.id,
                    onClick = { selectedAdGuard = service.id },
                    label = { Text(service.name) },
                )
            }
            when (val current = login) {
                is CleartextLogin.Warn -> Text(current.text)
                is CleartextLogin.Refuse -> Text(current.text)
                CleartextLogin.Encrypted -> Unit
            }
            if (chosen?.url?.trim()?.startsWith("http://") == true) {
                Row {
                    Checkbox(checked = allowHttp, onCheckedChange = { allowHttp = it })
                    Text("Allow plain HTTP login for this service")
                }
                Text("The password is sent without encryption.")
            }
            Text("AdGuard has no read-only user. This is an admin login stored only in the keystore-backed secret box.")
            listOf(10, 30, 60).forEach { choice ->
                FilterChip(selected = minutes == choice, onClick = { minutes = choice }, label = { Text("$choice min") })
            }
            OutlinedTextField(user, { user = it }, label = { Text("Username") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                pass,
                { pass = it },
                label = { Text("Password") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = {
                if (user.isBlank() || pass.isBlank() || chosen == null) return@Button
                val service = chosen
                val origin = loginOrigin(service.url) ?: return@Button
                val optedIn = allowHttp
                scope.launch(Dispatchers.IO) {
                    val onLan = container.gate.decide(service.url, asUrl = true).allowed
                    val decision = cleartextLogin(service.url, pauseLoginAllowlist(savedAllowlist, origin, optedIn), onLan)
                    if (!onLan || decision is CleartextLogin.Refuse) {
                        if (!optedIn && service.url.trim().startsWith("http://")) {
                            container.settings.setCleartextHost(origin, false)
                        }
                        withContext(Dispatchers.Main) { saved = "Plain http is off for this service." }
                        return@launch
                    }
                    if (service.url.trim().startsWith("http://")) container.settings.setCleartextHost(origin, optedIn)
                    container.secrets.put(SecretBox.ADGUARD, encodeAdGuardLogin(origin, user, pass))
                    container.settings.setAdGuard(service.id, minutes, service.name)
                    setTileEnabled(context, PauseTileService::class.java, true)
                    withContext(Dispatchers.Main) { saved = "Pause tile uses ${service.name}" }
                }
            }) { Text("Save pause tile") }
        }
        saved?.let { Text(it) }
    }
}
