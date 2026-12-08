package dev.heems.labdeck.widget

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.updateAll
import dev.heems.labdeck.LabDeckApplication
import dev.heems.labdeck.ui.theme.LabDeckTheme
import kotlinx.coroutines.launch

class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as LabDeckApplication).container
        setContent {
            LabDeckTheme {
                WidgetPicker(container, onDone = { finish() })
            }
        }
    }
}

@Composable
private fun WidgetPicker(container: dev.heems.labdeck.AppContainer, onDone: () -> Unit) {
    val services by container.repository.services.collectAsState(initial = emptyList())
    val selected = remember { mutableStateListOf<String>() }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Choose up to 4 services")
        services.forEach { service ->
            ListItem(
                headlineContent = { Text(service.name) },
                leadingContent = {
                    Checkbox(
                        checked = service.id in selected,
                        onCheckedChange = { on ->
                            if (on && selected.size < 4) selected += service.id
                            if (!on) selected -= service.id
                        },
                    )
                },
            )
        }
        Button(onClick = {
            scope.launch {
                container.settings.setWidgetServices(selected.toList())
                LabDeckWidget().updateAll(container.applicationContext)
                onDone()
            }
        }) { Text("Save") }
    }
}
