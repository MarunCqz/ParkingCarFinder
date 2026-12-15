package com.parkingcarfinder.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.parkingcarfinder.app.ui.ParkingTheme

class MainActivity : ComponentActivity() {
    private var openComposer by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ReminderNotifications.ensureChannel(this)
        openComposer = intent.consumeOpenComposer()
        setContent {
            ParkingTheme {
                ParkingApp(
                    openComposerSignal = openComposer,
                    onComposerSignalConsumed = { openComposer = false },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.consumeOpenComposer()) openComposer = true
    }

    private fun Intent.consumeOpenComposer(): Boolean {
        val shouldOpen = getBooleanExtra(ReminderNotifications.EXTRA_OPEN_NEW_RECORD, false)
        removeExtra(ReminderNotifications.EXTRA_OPEN_NEW_RECORD)
        return shouldOpen
    }
}
