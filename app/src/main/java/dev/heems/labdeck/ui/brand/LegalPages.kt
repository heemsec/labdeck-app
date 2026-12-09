package dev.heems.labdeck.ui.brand

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

enum class LegalPage { Privacy, Terms }

@Composable
fun LegalDocument(page: LegalPage, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        TextButton(onClick = onBack) { Text("Back") }
        Text(
            if (page == LegalPage.Privacy) "Privacy policy" else "Terms",
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            legalBody(page),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

fun legalBody(page: LegalPage): String = when (page) {
    LegalPage.Privacy ->
        "LabDeck does not use ads or tracking. Hosts, tokens, and check history stay on this device. " +
            "Questions about this policy: ${Brand.SUPPORT_EMAIL}"
    LegalPage.Terms ->
        "LabDeck is provided as-is for use on your own network. " +
            "Questions about these terms: ${Brand.SUPPORT_EMAIL}"
}
