package dev.heems.labdeck.integrations.grafana

/** Saved dashboard URLs. Grafana has no API client; each line opens in the browser. */
fun grafanaLinks(raw: String): List<String> =
    raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
