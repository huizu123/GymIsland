package com.gymisland.timer

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

private val BgDark = Color(0xFF0D0F14)
private val CardDark = Color(0xFF161A23)
private val CardHighlight = Color(0xFF1E2430)
private val NeonLime = Color(0xFFB8FF3C)
private val SkyBlue = Color(0xFF38BDF8)
private val AlertOrange = Color(0xFFFF6B35)
private val TextPrimary = Color(0xFFF1F5F9)
private val TextSecondary = Color(0xFF94A3B8)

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
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = NeonLime,
                    background = BgDark,
                    surface = CardDark,
                    onPrimary = Color(0xFF0A0C10),
                    onBackground = TextPrimary,
                    onSurface = TextPrimary
                )
            ) {
                GymIslandScreen(
                    refreshTick = permissionRefreshTick,
                    onRequestNotification = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            requestNotificationPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onOpenOverlaySettings = { openOverlayPermission() },
                    onRequestBatteryWhitelist = { requestBatteryWhitelist() },
                    onOpenAppDetails = { openAppDetailsSettings() }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // 打开程序本体时，灵动岛平滑消失
        WorkoutStore.setAppForeground(true)
        if (WorkoutStore.state.value.phase != TimerPhase.IDLE) {
            TimerForegroundService.sendAction(this, TimerForegroundService.ACTION_REFRESH_UI)
        }
    }

    override fun onResume() {
        super.onResume()
        permissionRefreshTick++
    }

    override fun onStop() {
        super.onStop()
        // 最小化/切屏去刷 B站、抖音时，灵动岛 Q 弹出现
        WorkoutStore.setAppForeground(false)
        if (WorkoutStore.state.value.phase != TimerPhase.IDLE) {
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
private fun GymIslandScreen(
    refreshTick: Int,
    onRequestNotification: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onRequestBatteryWhitelist: () -> Unit,
    onOpenAppDetails: () -> Unit
) {
    val context = LocalContext.current
    val state by WorkoutStore.state.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }

    val hasOverlay = remember(refreshTick) { Settings.canDrawOverlays(context) }
    val hasNotification = remember(refreshTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
    val isBatteryIgnored = remember(refreshTick) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 顶部标题栏
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "健身灵动岛",
                        color = TextPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "切屏刷 B站 / 抖音自动弹出顶部灵动岛",
                        color = TextSecondary,
                        fontSize = 13.sp
                    )
                }
                IconButton(onClick = onOpenAppDetails) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "vivo 后台权限设置",
                        tint = TextSecondary
                    )
                }
            }
        }

        // vivo 权限与保活一键检查卡片
        if (!hasOverlay || !hasNotification || !isBatteryIgnored) {
            item {
                PermissionSetupCard(
                    hasOverlay = hasOverlay,
                    hasNotification = hasNotification,
                    isBatteryIgnored = isBatteryIgnored,
                    onOpenOverlaySettings = onOpenOverlaySettings,
                    onRequestNotification = onRequestNotification,
                    onRequestBatteryWhitelist = onRequestBatteryWhitelist
                )
            }
        }

        // 核心计时控制大卡片
        item {
            ActiveTimerCard(
                state = state,
                onStartWorkout = {
                    TimerForegroundService.sendAction(context, TimerForegroundService.ACTION_START_WORKOUT)
                },
                onStartRest = {
                    TimerForegroundService.sendAction(context, TimerForegroundService.ACTION_START_REST)
                },
                onAdjustSec = { delta ->
                    TimerForegroundService.sendAction(context, TimerForegroundService.ACTION_ADJUST_SEC) {
                        putExtra(TimerForegroundService.EXTRA_DELTA_SEC, delta)
                    }
                },
                onNextSet = {
                    TimerForegroundService.sendAction(context, TimerForegroundService.ACTION_NEXT_SET)
                },
                onStop = {
                    TimerForegroundService.sendAction(context, TimerForegroundService.ACTION_STOP)
                }
            )
        }

        // 灵动岛与提醒设置卡片
        item {
            IslandSettingsCard(
                state = state,
                onToggleIsland = { enabled ->
                    WorkoutStore.setIslandEnabled(enabled)
                    if (state.phase != TimerPhase.IDLE) {
                        TimerForegroundService.sendAction(context, TimerForegroundService.ACTION_REFRESH_UI)
                    }
                },
                onOffsetChange = { offsetDp ->
                    WorkoutStore.setIslandOffsetY(context, offsetDp)
                    if (state.phase != TimerPhase.IDLE) {
                        TimerForegroundService.sendAction(context, TimerForegroundService.ACTION_REFRESH_UI)
                    }
                },
                onToggleVibrate = { WorkoutStore.setVibrateEnabled(context, it) },
                onToggleSound = { WorkoutStore.setSoundEnabled(context, it) }
            )
        }

        // 训练动作列表标题
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "今日动作计划",
                    color = TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("添加动作", color = NeonLime)
                }
            }
        }

        // 动作列表项
        itemsIndexed(state.exercises, key = { _, item -> item.id }) { index, item ->
            val selected = index == state.currentExerciseIndex
            ExerciseRowCard(
                item = item,
                selected = selected,
                canDelete = state.exercises.size > 1,
                onSelect = {
                    WorkoutStore.selectExercise(index)
                    if (state.phase != TimerPhase.IDLE) {
                        TimerForegroundService.sendAction(context, TimerForegroundService.ACTION_REFRESH_UI)
                    }
                },
                onDelete = {
                    WorkoutStore.removeExercise(context, item.id)
                }
            )
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showAddDialog) {
        AddExerciseDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { name, sets, rest ->
                WorkoutStore.addExercise(context, name, sets, rest)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun PermissionSetupCard(
    hasOverlay: Boolean,
    hasNotification: Boolean,
    isBatteryIgnored: Boolean,
    onOpenOverlaySettings: () -> Unit,
    onRequestNotification: () -> Unit,
    onRequestBatteryWhitelist: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1F1B16)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color(0xFF473822), RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "首次使用请开启以下权限（防 vivo 杀后台 & 显示灵动岛）",
                color = Color(0xFFFDE68A),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )

            if (!hasOverlay) {
                PermissionActionRow(
                    icon = Icons.Default.Timer,
                    title = "悬浮窗权限（顶部灵动岛必备）",
                    btnText = "去开启",
                    onClick = onOpenOverlaySettings
                )
            }
            if (!hasNotification) {
                PermissionActionRow(
                    icon = Icons.Default.NotificationsActive,
                    title = "通知权限（前台保活 & 实况通知）",
                    btnText = "去开启",
                    onClick = onRequestNotification
                )
            }
            if (!isBatteryIgnored) {
                PermissionActionRow(
                    icon = Icons.Default.BatteryChargingFull,
                    title = "电池无限制（防止切去刷视频被杀后台）",
                    btnText = "去设置",
                    onClick = onRequestBatteryWhitelist
                )
            }
        }
    }
}

@Composable
private fun PermissionActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    btnText: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(icon, contentDescription = null, tint = NeonLime, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(title, color = TextPrimary, fontSize = 13.sp)
        }
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = onClick,
            colors = ButtonDefaults.buttonColors(containerColor = NeonLime, contentColor = Color(0xFF0A0C10)),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            modifier = Modifier.height(32.dp)
        ) {
            Text(btnText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ActiveTimerCard(
    state: WorkoutState,
    onStartWorkout: () -> Unit,
    onStartRest: () -> Unit,
    onAdjustSec: (Int) -> Unit,
    onNextSet: () -> Unit,
    onStop: () -> Unit
) {
    val ex = state.currentExercise
    val exName = ex?.name ?: "请选择动作"
    val borderColor = when (state.phase) {
        TimerPhase.ALERTING -> NeonLime
        TimerPhase.RESTING -> Color(0xFF2D3A24)
        TimerPhase.WORKING -> Color(0xFF1F3647)
        TimerPhase.IDLE -> Color(0xFF242A36)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, borderColor, RoundedCornerShape(24.dp))
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(exName, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "第 ${state.currentSet} / ${ex?.totalSets ?: 4} 组 · 默认间歇 ${ex?.restSeconds ?: 90} 秒",
                        color = TextSecondary,
                        fontSize = 13.sp
                    )
                }

                val badgeColor = when (state.phase) {
                    TimerPhase.RESTING -> NeonLime
                    TimerPhase.ALERTING -> AlertOrange
                    TimerPhase.WORKING -> SkyBlue
                    TimerPhase.IDLE -> TextSecondary
                }
                val badgeText = when (state.phase) {
                    TimerPhase.RESTING -> "组间休息"
                    TimerPhase.ALERTING -> "休息结束!"
                    TimerPhase.WORKING -> "训练中"
                    TimerPhase.IDLE -> "未开始"
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(badgeColor.copy(alpha = 0.16f))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(badgeText, color = badgeColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(18.dp))

            val displayTimer = when (state.phase) {
                TimerPhase.RESTING -> formatCountdown(state.remainingMs)
                TimerPhase.ALERTING -> "00:00"
                else -> formatCountdown((ex?.restSeconds ?: 90) * 1000L)
            }
            Text(
                text = displayTimer,
                color = if (state.phase == TimerPhase.ALERTING) NeonLime else TextPrimary,
                fontSize = 56.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )

            if (state.phase == TimerPhase.RESTING) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { state.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = NeonLime,
                    trackColor = CardHighlight
                )
            }

            Spacer(Modifier.height(20.dp))

            when (state.phase) {
                TimerPhase.IDLE -> {
                    Button(
                        onClick = onStartWorkout,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonLime, contentColor = Color(0xFF0A0C10)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("开始训练（切后台自动显示灵动岛）", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }

                TimerPhase.WORKING -> {
                    Button(
                        onClick = onStartRest,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonLime, contentColor = Color(0xFF0A0C10)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Text("完成第 ${state.currentSet} 组 · 开始倒计时", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onStop,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("结束训练并关闭灵动岛", color = TextSecondary)
                    }
                }

                TimerPhase.RESTING -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onAdjustSec(-15) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("-15秒", color = TextPrimary)
                        }
                        OutlinedButton(
                            onClick = { onAdjustSec(15) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("+15秒", color = TextPrimary)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onNextSet,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonLime, contentColor = Color(0xFF0A0C10)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Text("提前结束休息 · 开始下一组", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }

                TimerPhase.ALERTING -> {
                    Button(
                        onClick = onNextSet,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonLime, contentColor = Color(0xFF0A0C10)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Text("休息结束！开始下一组", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { onAdjustSec(30) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("再多休 30 秒", color = TextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun IslandSettingsCard(
    state: WorkoutState,
    onToggleIsland: (Boolean) -> Unit,
    onOffsetChange: (Int) -> Unit,
    onToggleVibrate: (Boolean) -> Unit,
    onToggleSound: (Boolean) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("切后台显示顶部灵动岛", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text("最小化时弹出，轻点展开再点回主页，点外部收起", color = TextSecondary, fontSize = 12.sp)
                }
                Switch(
                    checked = state.islandEnabled,
                    onCheckedChange = onToggleIsland,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF0A0C10), checkedTrackColor = NeonLime)
                )
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("顶部位置微调（0 dp 紧贴状态栏）", color = TextSecondary, fontSize = 12.sp)
                    Text("${state.islandOffsetYDp} dp", color = NeonLime, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
                Slider(
                    value = state.islandOffsetYDp.toFloat(),
                    onValueChange = { onOffsetChange(it.toInt()) },
                    valueRange = 0f..50f,
                    colors = SliderDefaults.colors(thumbColor = NeonLime, activeTrackColor = NeonLime)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("到点震动", color = TextPrimary, fontSize = 14.sp)
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = state.vibrateEnabled,
                        onCheckedChange = onToggleVibrate,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF0A0C10), checkedTrackColor = NeonLime)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("简要提示音", color = TextPrimary, fontSize = 14.sp)
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = state.soundEnabled,
                        onCheckedChange = onToggleSound,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF0A0C10), checkedTrackColor = NeonLime)
                    )
                }
            }
        }
    }
}

@Composable
private fun ExerciseRowCard(
    item: ExerciseItem,
    selected: Boolean,
    canDelete: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = if (selected) CardHighlight else CardDark),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) NeonLime else Color(0xFF202633),
                shape = RoundedCornerShape(16.dp)
            )
            .clickable { onSelect() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (selected) NeonLime else Color(0xFF334155))
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(item.name, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "${item.totalSets} 组 · 组间歇 ${item.restSeconds} 秒",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            if (canDelete) {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "删除动作",
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AddExerciseDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, Int, Int) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var sets by remember { mutableStateOf("4") }
    var restSec by remember { mutableStateOf("90") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardDark,
        title = { Text("添加训练动作", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("动作名称（如：上斜哑铃卧推）") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = sets,
                    onValueChange = { sets = it.filter { ch -> ch.isDigit() } },
                    label = { Text("目标组数") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                OutlinedTextField(
                    value = restSec,
                    onValueChange = { restSec = it.filter { ch -> ch.isDigit() } },
                    label = { Text("组间歇时长（秒）") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        name,
                        sets.toIntOrNull() ?: 4,
                        restSec.toIntOrNull() ?: 90
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = NeonLime, contentColor = Color(0xFF0A0C10))
            ) {
                Text("添加", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = TextSecondary)
            }
        }
    )
}
