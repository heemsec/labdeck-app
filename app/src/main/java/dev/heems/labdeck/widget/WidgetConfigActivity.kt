package dev.heems.labdeck.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.updateAll
import dev.heems.labdeck.AppContainer
import dev.heems.labdeck.LabDeckApplication
import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.ui.theme.LabDeckTheme
import kotlinx.coroutines.launch

class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val saved = (application as LabDeckApplication).container.settings.readNow()
        if (saved.appLock && dev.heems.labdeck.security.SessionLock.blocks()) {
            finish()
            return
        }
        dev.heems.labdeck.security.applySecureWindow(window, saved.flagSecure, showingSecrets = false, lockOn = saved.appLock)
        val appWidgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(Activity.RESULT_CANCELED)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val container = (application as LabDeckApplication).container
        val initial = WidgetPicks(this).get(appWidgetId).ifEmpty { container.settings.readNow().widgetServiceIds }
        setContent {
            LabDeckTheme {
                WidgetPicker(container, appWidgetId, initial, onDone = {
                    val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                    setResult(Activity.RESULT_OK, result)
                    finish()
                })
            }
        }
    }
}

@Composable
private fun WidgetPicker(
    container: AppContainer,
    appWidgetId: Int,
    initial: List<String>,
    onDone: () -> Unit,
) {
    val services by container.repository.services.collectAsState(initial = emptyList())
    val selected = remember { mutableStateListOf<String>().apply { addAll(initial) } }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Choose up to 4 services")
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(services, key = { it.id }) { service ->
                ServicePick(service, service.id in selected) { on ->
                    if (on && selected.size < 4) selected += service.id
                    if (!on) selected -= service.id
                }
            }
        }
        val context = androidx.compose.ui.platform.LocalContext.current
        Button(onClick = {
            val ids = selected.toList()
            scope.launch {
                WidgetPicks(context).put(appWidgetId, ids)
                container.settings.setWidgetServices(ids)
                LabDeckWidget().updateAll(container.applicationContext)
                onDone()
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Save") }
    }
}

@Composable
private fun ServicePick(service: ServiceEntity, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChecked)
        Text(service.name, modifier = Modifier.padding(start = 8.dp))
    }
}
