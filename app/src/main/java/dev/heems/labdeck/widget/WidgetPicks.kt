package dev.heems.labdeck.widget

import android.content.Context

/** Per-widget service picks. An empty list falls back to the global setting. */
class WidgetPicks(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun get(appWidgetId: Int): List<String> =
        prefs.getString(appWidgetId.toString(), null).orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.take(4)

    fun put(appWidgetId: Int, ids: List<String>) {
        prefs.edit().putString(appWidgetId.toString(), ids.take(4).joinToString(",")).commit()
    }

    fun remove(appWidgetId: Int) {
        prefs.edit().remove(appWidgetId.toString()).commit()
    }

    fun clear() {
        prefs.edit().clear().commit()
    }

    companion object {
        private const val PREFS = "labdeck_widget_picks"
    }
}
