package com.gymisland.timer

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

private enum class MainTab(val label: String) {
    TRAIN("训练"),
    LOAD("负荷"),
    PLAN("计划")
}

class MainActivity : ComponentActivity() {

    private var permissionRefreshTick by mutableIntStateOf(0)

    private val requestNotificationPerm = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        permissionRefreshTick++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WorkoutStore.init(this)

        setContent {
            val state by WorkoutStore.state.collectAsState()
            GymIslandTheme(settings = state.settings) {
                val colors = LocalGymColors.current

                SideEffect {
                    @Suppress("DEPRECATION")
                    window.statusBarColor = colors.background.toArgb()
                    @Suppress("DEPRECATION")
                    window.navigationBarColor = colors.surface.toArgb()
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    controller.isAppearanceLightStatusBars = !colors.isDark
                    controller.isAppearanceLightNavigationBars = !colors.isDark
                }

                GymRootContainer(
                    state = state,
                    permissionTick = permissionRefreshTick,
                    onRequestNotification = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            requestNotificationPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onOpenOverlaySettings = { openOverlayPermission() },
                    onRequestBatteryWhitelist = { requestBatteryWhitelist() },
                    onOpenSystemAppDetails = { openAppDetailsSettings() }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        WorkoutStore.setAppForeground(true)
        val phase = WorkoutStore.state.value.phase
        if (phase != TimerPhase.IDLE && phase != TimerPhase.COMPLETED) {
            TimerForegroundService.sendAction(this, TimerForegroundService.ACTION_REFRESH_UI)
        }
    }

    override fun onResume() {
        super.onResume()
        permissionRefreshTick++
    }

    override fun onStop() {
        super.onStop()
        WorkoutStore.setAppForeground(false)
        val phase = WorkoutStore.state.value.phase
        if (phase != TimerPhase.IDLE && phase != TimerPhase.COMPLETED) {
            TimerForegroundService.sendAction(this, TimerForegroundService.ACTION_REFRESH_UI)
        }
    }

    private fun openOverlayPermission() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        startActivity(intent)
    }

    @SuppressLint("BatteryLife")
    private fun requestBatteryWhitelist() {
        try {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
        } catch (_: Exception) {
            openAppDetailsSettings()
        }
    }

    private fun openAppDetailsSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
        }
        startActivity(intent)
    }
}

@Composable
private fun GymRootContainer(
    state: WorkoutState,
    permissionTick: Int,
    onRequestNotification: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onRequestBatteryWhitelist: () -> Unit,
    onOpenSystemAppDetails: () -> Unit
) {
    val colors = LocalGymColors.current
    var currentTab by remember { mutableStateOf(MainTab.TRAIN) }
    var showSettings by remember { mutableStateOf(false) }

    if (showSettings) {
        BackHandler { showSettings = false }
        SettingsScreen(
            state = state,
            permissionTick = permissionTick,
            onBack = { showSettings = false },
            onOpenOverlaySettings = onOpenOverlaySettings,
            onRequestNotification = onRequestNotification,
            onRequestBatteryWhitelist = onRequestBatteryWhitelist,
            onOpenSystemAppDetails = onOpenSystemAppDetails
        )
        return
    }

    Scaffold(
        containerColor = colors.background,
        bottomBar = {
            NavigationBar(
                containerColor = colors.surface,
                tonalElevation = 0.dp
            ) {
                MainTab.entries.forEach { tab ->
                    val selected = currentTab == tab
                    val icon = when (tab) {
                        MainTab.TRAIN -> Icons.Default.PlayArrow
                        MainTab.LOAD -> Icons.Default.Star
                        MainTab.PLAN -> Icons.Default.DateRange
                    }
                    NavigationBarItem(
                        selected = selected,
                        onClick = { currentTab = tab },
                        icon = { Icon(imageVector = icon, contentDescription = tab.label) },
                        label = {
                            Text(
                                text = tab.label,
                                fontSize = 11.5f.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = colors.onAccent,
                            selectedTextColor = colors.accent,
                            indicatorColor = colors.accent,
                            unselectedIconColor = colors.textSecondary,
                            unselectedTextColor = colors.textSecondary
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                MainTab.TRAIN -> TrainScreen(
                    state = state,
                    permissionTick = permissionTick,
                    onOpenSettings = { showSettings = true },
                    onGoToLoad = { currentTab = MainTab.LOAD }
                )
                MainTab.LOAD -> LoadScreen(
                    state = state,
                    onOpenSettings = { showSettings = true }
                )
                MainTab.PLAN -> PlanScreen(
                    state = state,
                    onOpenSettings = { showSettings = true },
                    onAppliedToToday = { currentTab = MainTab.TRAIN }
                )
            }
        }
    }
}
