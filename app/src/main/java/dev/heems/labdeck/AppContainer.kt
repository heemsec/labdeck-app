package dev.heems.labdeck

import android.content.Context

/**
 * Root of the manual dependency graph.
 *
 * Later phases register storage, the network stack, and settings here.
 * This phase only keeps the application context so the graph has one owner.
 */
class AppContainer(
    context: Context,
) {
    val applicationContext: Context = context.applicationContext
}
