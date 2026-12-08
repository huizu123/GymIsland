package com.gymisland.timer

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

@Composable
fun SettingsScreen(
    state: WorkoutState,
    permissionTick: Int,
    onBack: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onRequestNotification: () -> Unit,
    onRequestBatteryWhitelist: () -> Unit,
    onOpenSystemAppDetails: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalGymColors.current
    val settings = state.settings

    val hasOverlay = remember(permissionTick) { Settings.canDrawOverlays(context) }
    val hasNotification = remember(permissionTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
    val isBatteryIgnored = remember(permissionTick) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
    ) {
        // 顶部返回栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = colors.textPrimary
                )
            }
            Text("设置", color = colors.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. 外观模式与配色
            item {
                SettingsSectionCard(title = "外观与配色") {
                    Text("显示模式", color = colors.textSecondary, fontSize = 12.5f.sp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceElevated)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            val selected = settings.themeMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (selected) colors.accent else Color.Transparent)
                                    .clickable {
                                        WorkoutStore.updateSettings { it.copy(themeMode = mode) }
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.label,
                                    color = if (selected) colors.onAccent else colors.textSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text("主题配色", color = colors.textSecondary, fontSize = 12.5f.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        AccentTheme.entries.forEach { theme ->
                            val selected = settings.accentTheme == theme
                            val swatch = Color(theme.primaryHex)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.clickable {
                                    WorkoutStore.updateSettings { it.copy(accentTheme = theme) }
                                    if (state.phase != TimerPhase.IDLE) {
                                        TimerForegroundService.sendAction(context, TimerForegroundService.ACTION_REFRESH_UI)
                                    }
                                }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                        .border(
                                            width = if (selected) 2.5.dp else 0.dp,
                                            color = if (selected) colors.textPrimary else Color.Transparent,
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = Color(theme.darkOnPrimaryHex),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = theme.label,
                                    color = if (selected) colors.textPrimary else colors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }

            // 2. 侧边悬浮计时与提醒
            item {
                SettingsSectionCard(title = "侧边悬浮与提醒") {
                    SettingToggleRow(
                        title = "切后台侧边悬浮计时",
                        subtitle = "拖动自动贴边，不挡视频画面，到点自动展开",
                        checked = settings.edgeOverlayEnabled,
                        onCheckedChange = { enabled ->
                            WorkoutStore.updateSettings { it.copy(edgeOverlayEnabled = enabled) }
                            if (state.phase != TimerPhase.IDLE) {
                                TimerForegroundService.sendAction(context, TimerForegroundService.ACTION_REFRESH_UI)
                            }
                        }
                    )
                    SettingToggleRow(
                        title = "到点震动提醒",
                        subtitle = "休息结束时触发三段节奏震动",
                        checked = settings.vibrateEnabled,
                        onCheckedChange = { enabled ->
                            WorkoutStore.updateSettings { it.copy(vibrateEnabled = enabled) }
                        }
                    )
                    SettingToggleRow(
                        title = "到点简要提示音",
                        subtitle = "短暂压低视频音量而不暂停播放",
                        checked = settings.soundEnabled,
                        onCheckedChange = { enabled ->
                            WorkoutStore.updateSettings { it.copy(soundEnabled = enabled) }
                        }
                    )

                    OutlinedButton(
                        onClick = {
                            WorkoutStore.saveEdgePosition(dockRight = true, yFraction = 0.28f)
                            if (state.phase != TimerPhase.IDLE) {
                                TimerForegroundService.sendAction(context, TimerForegroundService.ACTION_RESET_EDGE_POS)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("重置侧边条位置（右侧上部）", color = colors.textPrimary, fontSize = 13.sp)
                    }
                }
            }

            // 3. 权限与 vivo 防杀后台中心
            item {
                SettingsSectionCard(title = "权限与后台保活（vivo 推荐）") {
                    PermissionStatusRow(
                        title = "悬浮窗权限",
                        granted = hasOverlay,
                        onClick = onOpenOverlaySettings
                    )
                    PermissionStatusRow(
                        title = "通知与实况权限",
                        granted = hasNotification,
                        onClick = onRequestNotification
                    )
                    PermissionStatusRow(
                        title = "电池无限制（防杀后台）",
                        granted = isBatteryIgnored,
                        onClick = onRequestBatteryWhitelist
                    )

                    OutlinedButton(
                        onClick = onOpenSystemAppDetails,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("打开系统应用详情（自启动 / 后台高耗电）", color = colors.textSecondary, fontSize = 12.5f.sp)
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    val colors = LocalGymColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.border, RoundedCornerShape(20.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalGymColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = colors.textSecondary, fontSize = 11.5f.sp)
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onAccent,
                checkedTrackColor = colors.accent
            )
        )
    }
}

@Composable
private fun PermissionStatusRow(
    title: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalGymColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceElevated)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = colors.textPrimary, fontSize = 13.5f.sp)
        Text(
            text = if (granted) "已开启" else "去开启 →",
            color = if (granted) colors.accent else colors.alertOrange,
            fontSize = 12.5f.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
