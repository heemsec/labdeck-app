package dev.heems.labdeck.data

import android.annotation.SuppressLint
import android.content.Context
import androidx.annotation.RequiresFeature
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewFeature

/**
 * Profiles that could not be deleted while this process still had them loaded.
 * The next cold start deletes them before any WebView is created.
 */
object PendingProfileWipe {
    private const val PREFS = "labdeck_profile_wipe"
    private const val KEY = "names"

    fun record(context: Context, names: List<String>) {
        val merged = (read(context) + names).map { it.trim() }.filter { it.startsWith("svc-") }.distinct()
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, merged.joinToString("\n"))
            .commit()
    }

    fun read(context: Context): List<String> =
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null)
            .orEmpty()
            .lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("svc-") }
            .distinct()
            .toList()

    fun consume(context: Context): List<String> {
        val names = read(context)
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY)
            .commit()
        return names
    }
}

/** Deletes profiles that are not loaded. Names that throw are returned for the next cold start. */
@SuppressLint("RequiresFeature")
@RequiresFeature(name = WebViewFeature.MULTI_PROFILE, enforcement = "androidx.webkit.WebViewFeature#isFeatureSupported")
fun labDeckProfiles(): ProfileStore = ProfileStore.getInstance()

@SuppressLint("RequiresFeature")
@RequiresFeature(name = WebViewFeature.MULTI_PROFILE, enforcement = "androidx.webkit.WebViewFeature#isFeatureSupported")
fun deleteNamedProfile(name: String) {
    labDeckProfiles().deleteProfile(name)
}

fun deleteServiceProfile(
    context: Context,
    serviceId: String,
    delete: (List<String>) -> List<String> = ::deleteUnloadedProfiles,
) {
    val failed = delete(listOf("svc-$serviceId"))
    if (failed.isNotEmpty()) PendingProfileWipe.record(context, failed)
}

fun deleteUnloadedProfiles(names: List<String>): List<String> {
    if (names.isEmpty()) return emptyList()
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) return emptyList()
    val failed = mutableListOf<String>()
    names.forEach { name ->
        try {
            deleteNamedProfile(name)
        } catch (_: Exception) {
            failed += name
        }
    }
    return failed
}

fun consumePendingProfiles(context: Context) {
    val names = PendingProfileWipe.consume(context)
    val failed = deleteUnloadedProfiles(names)
    if (failed.isNotEmpty()) PendingProfileWipe.record(context, failed)
}
