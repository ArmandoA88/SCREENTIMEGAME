package com.screentimegame.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.screentimegame.app.ui.ScreenBackground
import com.screentimegame.app.ui.palette
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.screentimegame.app.data.Store
import com.screentimegame.app.data.TodayState
import com.screentimegame.app.ui.AppTheme
import com.screentimegame.app.ui.DaySummaryDialog
import com.screentimegame.app.ui.RewardsScreen
import com.screentimegame.app.ui.SettingsScreen
import com.screentimegame.app.ui.StatsScreen
import com.screentimegame.app.ui.TodayScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var requestedTab by mutableIntStateOf(0)
    private var navigationRequest by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        DailyWorker.schedule(this)
        requestedTab = if (intent?.getStringExtra("open_tab") == "rewards") 2 else 0
        setContent { AppTheme { App(requestedTab, navigationRequest) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedTab = if (intent.getStringExtra("open_tab") == "rewards") 2 else 0
        navigationRequest++
    }
}

/** Pill-shaped navigation bar that floats above the bottom edge. */
@Composable
private fun FloatingNav(selected: Int, onSelect: (Int) -> Unit) {
    val p = palette()
    val shape = RoundedCornerShape(30.dp)
    val tabs = listOf(
        "Today" to Icons.Filled.Home,
        "Stats" to Icons.Filled.DateRange,
        "Rewards" to Icons.Filled.Star,
        "Settings" to Icons.Filled.Settings,
    )
    Row(
        Modifier
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, bottom = 12.dp, top = 4.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(p.cardTop, p.cardBottom)))
            .border(1.dp, p.border, shape)
            .padding(6.dp),
    ) {
        tabs.forEachIndexed { i, (name, icon) ->
            val active = selected == i
            val tint by animateColorAsState(if (active) p.good else p.muted, label = "navTint")
            val fill by animateColorAsState(
                if (active) p.good.copy(alpha = 0.14f) else Color.Transparent, label = "navFill",
            )
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(fill)
                    .selectable(selected = active, role = Role.Tab) { onSelect(i) }
                    .padding(vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                Spacer(Modifier.height(2.dp))
                Text(
                    name,
                    color = tint,
                    fontSize = 11.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun App(requestedTab: Int, navigationRequest: Int) {
    val ctx = LocalContext.current
    val store = remember { Store.get(ctx) }
    val lifecycleOwner = LocalLifecycleOwner.current

    var tab by rememberSaveable { mutableIntStateOf(requestedTab) }
    var today by remember { mutableStateOf<TodayState?>(null) }
    // Bumped whenever saved data changes, so screens re-read it.
    var version by remember { mutableIntStateOf(0) }
    var summaryDate by remember { mutableStateOf(store.unseenSummary) }
    var refreshRequest by remember { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    var observedFinalizedDate by remember { mutableStateOf(store.lastFinalized) }

    LaunchedEffect(navigationRequest) {
        if (navigationRequest > 0) tab = requestedTab
    }

    val askNotifications =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    // While the app is on screen, refresh the score every few seconds.
    LaunchedEffect(version, refreshRequest) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                refreshing = true
                try {
                    val (finalizedDate, state) = withContext(Dispatchers.IO) {
                        val state = DailyWorker.refresh(ctx)
                        store.lastFinalized to state
                    }
                    today = state
                    if (finalizedDate != observedFinalizedDate) {
                        observedFinalizedDate = finalizedDate
                        version++
                    }
                    summaryDate = store.unseenSummary
                } finally {
                    refreshing = false
                }
                delay(5000)
            }
        }
    }

    ScreenBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            bottomBar = { FloatingNav(tab) { tab = it } },
        ) { padding ->
            Crossfade(tab, Modifier.fillMaxSize().padding(padding), tween(220), label = "tab") { shown ->
                when (shown) {
                    0 -> TodayScreen(
                        today,
                        onRefresh = { refreshRequest++ },
                        refreshing = refreshing,
                        onOpenRewards = { tab = 2 },
                    )
                    1 -> StatsScreen(version)
                    2 -> RewardsScreen(version) { version++ }
                    else -> SettingsScreen(today?.hasPermission == true) { version++ }
                }
            }
        }
    }

    summaryDate?.let { date ->
        val record = remember(date, version) { store.history().lastOrNull { it.date == date } }
        if (record == null) {
            store.unseenSummary = null
            summaryDate = null
        } else {
            DaySummaryDialog(record, store.bank) {
                store.unseenSummary = null
                summaryDate = null
            }
        }
    }
}
