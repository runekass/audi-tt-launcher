package no.kasseth.ttlauncher.feature.widgets

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import java.time.ZonedDateTime

/**
 * Current time, updated each minute and whenever the clock or time zone is changed.
 * Head units often correct their clock shortly after power-on, so a plain timer is not enough.
 */
@Composable
fun rememberCurrentTime(): ZonedDateTime {
    val context = LocalContext.current
    var now by remember { mutableStateOf(ZonedDateTime.now()) }

    LifecycleStartEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                now = ZonedDateTime.now()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        now = ZonedDateTime.now()
        onStopOrDispose { context.unregisterReceiver(receiver) }
    }
    return now
}
