package com.zul3.pixpress.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.zul3.pixpress.work.Scheduler
import com.zul3.pixpress.work.WatchdogWorker
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PixPressTheme { AppRoot() } }
    }

    override fun onResume() {
        super.onResume()
        val ctx = applicationContext
        thread {
            Scheduler.sync(ctx)
            WatchdogWorker.check(ctx)
        }
    }
}

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    GALLERY("Gallery", Icons.Rounded.PhotoLibrary),
    SETTINGS("Settings", Icons.Rounded.Tune),
    ABOUT("About", Icons.Rounded.Info),
}

@Composable
fun AppRoot() {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var showLog by rememberSaveable { mutableStateOf(false) }
    // Bumped every time the app comes back to the front, so screens re-check permissions.
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumeTick++
        onPauseOrDispose { }
    }

    BackHandler(enabled = showLog) { showLog = false }
    BackHandler(enabled = !showLog && tab != Tab.HOME) { tab = Tab.HOME }

    if (showLog) {
        UpdateLogScreen(onBack = { showLog = false })
        return
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { Icon(t.icon, null) },
                        label = { Text(t.label) },
                    )
                }
            }
        },
    ) { pad ->
        when (tab) {
            Tab.HOME -> HomeScreen(pad, resumeTick, onOpenSettings = { tab = Tab.SETTINGS })
            Tab.GALLERY -> GalleryScreen(pad, resumeTick)
            Tab.SETTINGS -> SettingsScreen(pad)
            Tab.ABOUT -> AboutScreen(pad, onOpenLog = { showLog = true })
        }
    }
}
