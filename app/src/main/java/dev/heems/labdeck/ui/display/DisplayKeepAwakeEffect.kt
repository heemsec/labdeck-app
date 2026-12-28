package dev.heems.labdeck.ui.display

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.heems.labdeck.display.DisplayKeepAwake
import dev.heems.labdeck.display.shouldKeepScreenOn
import dev.heems.labdeck.security.applyKeepScreenOn
import dev.heems.labdeck.security.devicePluggedIn

@Composable
fun DisplayKeepAwakeEffect(
    displayOpen: Boolean,
    locked: Boolean,
    policy: DisplayKeepAwake,
) {
    val activity = LocalActivity.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var pluggedIn by remember { mutableStateOf(devicePluggedIn(context)) }
    var resumed by remember { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                pluggedIn = devicePluggedIn(context)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            resumed = true
            try {
                kotlinx.coroutines.awaitCancellation()
            } finally {
                resumed = false
            }
        }
    }
    val enabled = resumed && shouldKeepScreenOn(displayOpen, locked, policy, pluggedIn)
    LaunchedEffect(activity, enabled) {
        val window = activity?.window ?: return@LaunchedEffect
        applyKeepScreenOn(window, enabled)
    }
    DisposableEffect(activity) {
        onDispose {
            activity?.window?.let { applyKeepScreenOn(it, false) }
        }
    }
}
