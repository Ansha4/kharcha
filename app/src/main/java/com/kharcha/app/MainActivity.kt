package com.kharcha.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.kharcha.app.ui.KharchaTheme
import com.kharcha.app.ui.OverviewScreen
import com.kharcha.app.ui.SettingsScreen
import com.kharcha.app.ui.TransactionsScreen
import java.time.YearMonth

class MainActivity : ComponentActivity() {
    private val resumeTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Popup.ensureChannel(this)
        setContent {
            KharchaTheme { App(resumeTick.intValue) }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick.intValue++   // re-check permissions when coming back from Settings
    }
}

private data class Tab(val label: String, val icon: ImageVector)

private val TABS = listOf(
    Tab("Overview", Icons.Filled.Home),
    Tab("Payments", Icons.AutoMirrored.Filled.List),
    Tab("Settings", Icons.Filled.Settings),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun App(resumeTick: Int) {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var showUncategorised by remember { mutableStateOf(false) }
    val setupOk = remember(resumeTick) { Perms.allGood(ctx) }

    // First launch: ask for notification permission, and send the user to setup if needed.
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (!Perms.notifications(ctx) && Build.VERSION.SDK_INT >= 33) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (!Perms.allGood(ctx)) tab = 2
    }

    Scaffold(
        topBar = {
            TopAppBar(title = {
                Text(if (tab == 0) "Kharcha" else TABS[tab].label, fontWeight = FontWeight.Bold)
            })
        },
        bottomBar = {
            NavigationBar {
                TABS.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i; showUncategorised = false },
                        icon = { Icon(t.icon, contentDescription = null) },
                        label = { Text(t.label) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                0 -> OverviewScreen(
                    month = month,
                    onMonth = { month = it },
                    setupOk = setupOk,
                    onFixSetup = { tab = 2 },
                    onSeeUncategorised = { showUncategorised = true; tab = 1 },
                )
                1 -> TransactionsScreen(month, { month = it }, showUncategorised)
                else -> SettingsScreen(resumeTick)
            }
        }
    }
}
