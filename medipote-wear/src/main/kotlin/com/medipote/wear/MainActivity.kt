package com.medipote.wear

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import com.medipote.wear.ui.MediPoteWearApp

class MainActivity : ComponentActivity() {
    private val askPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        // Granted or not, the phone must know whether the watch rings by itself.
        WearLink.hello(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MediPoteWearApp() }
        // Notifications (the reminders) and "nearby devices" (the direct Bluetooth link with the phone).
        val missing = buildList {
            if (Build.VERSION.SDK_INT >= 33 && !Reminders.canNotify(this@MainActivity)) add(Manifest.permission.POST_NOTIFICATIONS)
            if (!BtLink.hasPermission(this@MainActivity)) add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (missing.isNotEmpty()) askPermissions.launch(missing.toTypedArray())
    }

    override fun onResume() {
        super.onResume()
        // Opening the app asks the phone for a fresh state.
        WearLink.hello(this)
        Reminders.schedule(this)
    }
}
