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

enum class LegalPage { Privacy, Terms, Licenses }

@Composable
fun LegalDocument(page: LegalPage, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        TextButton(onClick = onBack) { Text("Back") }
        Text(
            when (page) {
                LegalPage.Privacy -> "Privacy policy"
                LegalPage.Terms -> "Terms"
                LegalPage.Licenses -> "Licenses"
            },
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
        "HomeLab Deck does not use ads or tracking. Hosts, tokens, and check history stay on this device. " +
            "Crash reports stay off unless you turn them on, and a build without a Sentry address cannot send one. When you turn them on, a redacted report goes to Sentry in the United States. A report does not include hosts, addresses, or tokens. " +
            "The public policy is ${Brand.PRIVACY_URL}. " +
            "Questions about this policy: ${Brand.SUPPORT_EMAIL}"
    LegalPage.Terms ->
        "HomeLab Deck is provided as-is for use on your own network. " +
            "Questions about these terms: ${Brand.SUPPORT_EMAIL}"
    LegalPage.Licenses ->
        "Manrope and IBM Plex Mono are included under the SIL Open Font License. " +
            "Navigation symbols are Material Symbols, Apache 2.0. " +
            "Service logos are from selfh.st/icons (CC BY 4.0). Logos identify services only."
}
