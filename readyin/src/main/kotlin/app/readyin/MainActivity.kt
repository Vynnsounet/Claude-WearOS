package app.readyin

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.readyin.ui.LibraryScreen
import app.readyin.ui.ReadyinTheme
import app.readyin.ui.ReaderScreen

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by vm.settings.collectAsState()
            val session by vm.session.collectAsState()
            ReadyinTheme(settings.theme) {
                Crossfade(session, label = "screen") { s ->
                    if (s == null) LibraryScreen(vm) else ReaderScreen(vm, s)
                }
            }
        }
        if (savedInstanceState == null) handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** "Open with readyin'" from a file manager: copy the file into the shelf and start it. */
    private fun handle(intent: Intent?) {
        val uri = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.data ?: return
        vm.addBooks(listOf(uri), thenOpen = true)
    }
}
