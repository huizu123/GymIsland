package com.gymisland.timer

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun TrainScreen(
    state: WorkoutState,
    permissionTick: Int,
    onOpenSettings: () -> Unit,
    onGoToLoad: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalGymColors.current
    var showAddDialog by remember { mutableStateOf(false) }

    val needsPermission = remember(permissionTick) {
        val noOverlay = !Settings.canDrawOverlays(context)
        val noNotif = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        noOverlay || noNotif
    }

    val today = LocalDate.now()
    val weekday = today.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.CHINA)
    val todayFocus = state.dayPlans[state.todayKey]?.focusGroup
        ?: state.currentExercise?.muscleGroup

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 极简顶栏
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${today.monthValue}月${today.dayOfMonth}日 $weekday",
                        color = colors.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (todayFocus != null) {
                        val fc = Color(todayFocus.colorHex)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(fc.copy(alpha = 0.16f))
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = todayFocus.label,
                                color = fc,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "设置",
                        tint = colors.textSecondary
                    )
                }
            }
        }

        // 缺少悬浮窗/通知权限提醒
        if (needsPermission) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.alertOrange.copy(alpha = 0.14f))
                        .border(1.dp, colors.alertOrange.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .clickable { onOpenSettings() }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "尚未开启悬浮窗或通知权限，点击前往设置",
                        color = colors.alertOrange,
                        fontSize = 12.5f.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text("去设置 →", color = colors.alertOrange, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 今日总动作数 & 总组数 双进度条概览卡
        item {
            WorkoutOverviewProgressCard(state = state)
        }

        // 全部训练完成 -> 精美动画鼓励卡片；否则显示核心计时主卡片
        item {
            if (state.phase == TimerPhase.COMPLETED) {
                WorkoutCompletedCard(
                    state = state,
                    onGoToLoad = onGoToLoad,
                    onRestart = {
                        WorkoutStore.resetTodayWorkout()
                    }
                )
            } else {
                HeroTimerCard(
                    state = state,
                    onStartWorkout = {
                        TimerForegroundService.sendAction(context, TimerForegroundService.ACTION_START_WORKOUT)
                    },
                    onCompleteSet = {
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
        }

        // 今日动作清单标题
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "今日动作",
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.accent)
                    Spacer(Modifier.width(4.dp))
                    Text("添加", color = colors.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // 动作列表
        itemsIndexed(state.exercises, key = { _, item -> item.id }) { index, item ->
            ExerciseProgressRow(
                item = item,
                selected = index == state.currentExerciseIndex && state.phase != TimerPhase.COMPLETED,
                canDelete = state.exercises.size > 1,
                onSelect = {
                    WorkoutStore.selectExercise(index)
                    if (state.phase != TimerPhase.IDLE && state.phase != TimerPhase.COMPLETED) {
                        TimerForegroundService.sendAction(context, TimerForegroundService.ACTION_REFRESH_UI)
                    }
                },
                onDelete = { WorkoutStore.removeTodayExercise(item.id) }
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showAddDialog) {
        AddExerciseDialog(
            defaultGroup = todayFocus ?: MuscleGroup.CHEST,
            onDismiss = { showAddDialog = false },
            onConfirm = { name, group, sets, rest ->
                WorkoutStore.addTodayExercise(name, group, sets, rest)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun WorkoutCompletedCard(
    state: WorkoutState,
    onGoToLoad: () -> Unit,
    onRestart: () -> Unit
) {
    val colors = LocalGymColors.current
    val infiniteTransition = rememberInfiniteTransition(label = "celebration")
    val haloScale by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "haloScale"
    )
    val sparklePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(6000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sparklePhase"
    )

    val quotes = remember {
        listOf(
            "自律是最顶级的天赋，今天又强了一点！",
            "每一组坚持都在重塑更好的自己，干得漂亮！",
            "计划全部打卡完成，好好拉伸补充蛋白质吧！"
        )
    }
    val quote = quotes[state.totalCompletedSets % quotes.size]

    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, colors.accent.copy(alpha = 0.65f), RoundedCornerShape(26.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 动画奖杯 + 环绕彩星礼花
            Box(
                modifier = Modifier.size(144.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val baseR = size.minDimension * 0.34f

                    // 脉冲光环
                    drawCircle(
                        color = colors.accent.copy(alpha = 0.14f),
                        radius = baseR * haloScale * 1.25f,
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = colors.accent.copy(alpha = 0.22f),
                        radius = baseR * 0.96f,
                        center = Offset(cx, cy)
                    )

                    // 环绕彩点礼花
                    val confettiColors = listOf(
                        colors.accent,
                        Color(0xFFF59E0B),
                        Color(0xFF38BDF8),
                        Color(0xFFFB7185),
                        Color(0xFFA78BFA),
                        Color(0xFF22C55E)
                    )
                    for (i in 0 until 12) {
                        val angleRad = Math.toRadians((sparklePhase + i * 30f).toDouble())
                        val orbit = baseR * (if (i % 2 == 0) 1.38f else 1.18f)
                        val px = cx + (cos(angleRad) * orbit).toFloat()
                        val py = cy + (sin(angleRad) * orbit).toFloat()
                        drawCircle(
                            color = confettiColors[i % confettiColors.size],
                            radius = if (i % 2 == 0) 5.5f else 3.8f,
                            center = Offset(px, py)
                        )
                    }

                    // 简洁精致的奖杯图形
                    val gold = Color(0xFFF59E0B)
                    // 杯身
                    drawRoundRect(
                        color = gold,
                        topLeft = Offset(cx - 28f, cy - 30f),
                        size = Size(56f, 40f),
                        cornerRadius = CornerRadius(14f, 14f)
                    )
                    // 左右把手
                    drawArc(
                        color = gold,
                        startAngle = 90f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(cx - 42f, cy - 22f),
                        size = Size(22f, 24f),
                        style = Stroke(width = 6f, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = gold,
                        startAngle = -90f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(cx + 20f, cy - 22f),
                        size = Size(22f, 24f),
                        style = Stroke(width = 6f, cap = StrokeCap.Round)
                    )
                    // 底座柱与底座
                    drawRoundRect(
                        color = gold,
                        topLeft = Offset(cx - 6f, cy + 8f),
                        size = Size(12f, 16f),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                    drawRoundRect(
                        color = gold,
                        topLeft = Offset(cx - 22f, cy + 22f),
                        size = Size(44f, 10f),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }

                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = "今日训练圆满结束！",
                color = colors.textPrimary,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = quote,
                color = colors.textSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(14.dp))

            // 战绩统计芯片
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatPill("完成动作", "${state.exercises.size} 项", colors.accent)
                StatPill("有效总组数", "${state.totalCompletedSets} 组", colors.workingBlue)
            }

            Spacer(Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRestart,
                    shape = RoundedCornerShape(15.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("再来一轮", color = colors.textSecondary, fontSize = 13.5f.sp)
                }
                Button(
                    onClick = onGoToLoad,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                    shape = RoundedCornerShape(15.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("查看今日负荷", fontSize = 14.5f.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun StatPill(label: String, value: String, tint: Color) {
    val colors = LocalGymColors.current
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceElevated)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = tint, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        Text(label, color = colors.textSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun WorkoutOverviewProgressCard(state: WorkoutState) {
    val colors = LocalGymColors.current
    val exProgress by animateFloatAsState(
        targetValue = state.overallExerciseProgress,
        animationSpec = tween(350),
        label = "exProgress"
    )
    val setProgress by animateFloatAsState(
        targetValue = state.overallSetsProgress,
        animationSpec = tween(350),
        label = "setProgress"
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.border, RoundedCornerShape(20.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("动作进度", color = colors.textSecondary, fontSize = 12.sp)
                    Text(
                        "${state.completedExercisesCount}/${state.exercises.size}",
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
                SleekLinearBar(progress = exProgress, fillColor = colors.accent, trackColor = colors.trackBg)
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("总组数", color = colors.textSecondary, fontSize = 12.sp)
                    Text(
                        "${state.totalCompletedSets}/${state.totalPlannedSets}",
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
                SleekLinearBar(progress = setProgress, fillColor = colors.workingBlue, trackColor = colors.trackBg)
            }
        }
    }
}

@Composable
fun SleekLinearBar(
    progress: Float,
    fillColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(7.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(7.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(fillColor)
        )
    }
}

@Composable
private fun HeroTimerCard(
    state: WorkoutState,
    onStartWorkout: () -> Unit,
    onCompleteSet: () -> Unit,
    onAdjustSec: (Int) -> Unit,
    onNextSet: () -> Unit,
    onStop: () -> Unit
) {
    val colors = LocalGymColors.current
    val ex = state.currentExercise
    val exName = ex?.name ?: "选择动作"
    val totalSets = ex?.totalSets ?: 4
    val completedSets = ex?.completedSets ?: 0

    val ringProgress by animateFloatAsState(
        targetValue = when (state.phase) {
            TimerPhase.RESTING -> 1f - state.restProgressFraction
            TimerPhase.ALERTING -> 1f
            TimerPhase.WORKING -> (completedSets.toFloat() / totalSets.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
            TimerPhase.IDLE, TimerPhase.COMPLETED -> 0f
        },
        animationSpec = tween(260),
        label = "ringProgress"
    )

    val ringColor = when (state.phase) {
        TimerPhase.RESTING -> colors.accent
        TimerPhase.ALERTING -> colors.alertOrange
        TimerPhase.WORKING -> colors.workingBlue
        TimerPhase.IDLE, TimerPhase.COMPLETED -> colors.accent.copy(alpha = 0.35f)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (state.phase == TimerPhase.ALERTING) 1.5.dp else 1.dp,
                color = if (state.phase == TimerPhase.ALERTING) colors.alertOrange else colors.border,
                shape = RoundedCornerShape(26.dp)
            )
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(exName, color = colors.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${ex?.muscleGroup?.label ?: ""} · 间歇 ${ex?.restSeconds ?: 90}s",
                        color = colors.textSecondary,
                        fontSize = 12.5f.sp
                    )
                }

                val statusLabel = when (state.phase) {
                    TimerPhase.RESTING -> "休息中"
                    TimerPhase.ALERTING -> "时间到"
                    TimerPhase.WORKING -> "第 ${state.currentSet}/$totalSets 组"
                    TimerPhase.IDLE, TimerPhase.COMPLETED -> "就绪"
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(ringColor.copy(alpha = 0.16f))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(statusLabel, color = ringColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(18.dp))

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(176.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeW = 10.dp.toPx()
                    drawArc(
                        color = colors.trackBg,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = 360f * ringProgress,
                        useCenter = false,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val timeStr = when (state.phase) {
                        TimerPhase.RESTING -> formatCountdown(state.remainingMs)
                        TimerPhase.ALERTING -> "00:00"
                        else -> formatCountdown((ex?.restSeconds ?: 90) * 1000L)
                    }
                    Text(
                        text = timeStr,
                        color = if (state.phase == TimerPhase.ALERTING) colors.alertOrange else colors.textPrimary,
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = when (state.phase) {
                            TimerPhase.RESTING -> "组间倒计时"
                            TimerPhase.ALERTING -> "准备下一组"
                            TimerPhase.WORKING -> "当前组进行中"
                            TimerPhase.IDLE, TimerPhase.COMPLETED -> "默认间歇"
                        },
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (i in 1..totalSets) {
                    val segColor = when {
                        i <= completedSets -> colors.accent
                        state.phase == TimerPhase.WORKING && i == state.currentSet -> colors.workingBlue.copy(alpha = 0.65f)
                        else -> colors.trackBg
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(segColor)
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            when (state.phase) {
                TimerPhase.IDLE, TimerPhase.COMPLETED -> {
                    Button(
                        onClick = onStartWorkout,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("开始训练", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }

                TimerPhase.WORKING -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onStop,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.height(50.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "结束", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("结束", color = colors.textSecondary, fontSize = 14.sp)
                        }
                        Button(
                            onClick = onCompleteSet,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("完成本组", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                TimerPhase.RESTING -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onAdjustSec(-15) },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier
                                .weight(0.9f)
                                .height(48.dp)
                        ) {
                            Text("-15s", color = colors.textPrimary, fontSize = 13.5f.sp)
                        }
                        Button(
                            onClick = onNextSet,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1.5f)
                                .height(48.dp)
                        ) {
                            Text("开始下组", fontSize = 14.5f.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onAdjustSec(15) },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier
                                .weight(0.9f)
                                .height(48.dp)
                        ) {
                            Text("+15s", color = colors.textPrimary, fontSize = 13.5f.sp)
                        }
                    }
                }

                TimerPhase.ALERTING -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onAdjustSec(30) },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.height(50.dp)
                        ) {
                            Text("+30s", color = colors.textPrimary, fontSize = 14.sp)
                        }
                        Button(
                            onClick = onNextSet,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                        ) {
                            Text("开始下组", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExerciseProgressRow(
    item: ExerciseItem,
    selected: Boolean,
    canDelete: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = LocalGymColors.current
    val groupColor = Color(item.muscleGroup.colorHex)
    val frac = (item.completedSets.toFloat() / item.totalSets.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)

    Card(
        colors = CardDefaults.cardColors(containerColor = if (selected) colors.surfaceElevated else colors.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) colors.accent else colors.border,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable { onSelect() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(groupColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = item.muscleGroup.shortLabel,
                    color = groupColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.name,
                        color = if (item.isDone) colors.textSecondary else colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${item.completedSets}/${item.totalSets} 组 · ${item.restSeconds}s",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                SleekLinearBar(
                    progress = frac,
                    fillColor = if (item.isDone) colors.accent else groupColor,
                    trackColor = colors.trackBg
                )
            }

            if (canDelete) {
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "删除",
                        tint = colors.textSecondary.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun AddExerciseDialog(
    defaultGroup: MuscleGroup,
    onDismiss: () -> Unit,
    onConfirm: (String, MuscleGroup, Int, Int) -> Unit
) {
    val colors = LocalGymColors.current
    var name by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf(defaultGroup) }
    var sets by remember { mutableStateOf("4") }
    var restSec by remember { mutableStateOf("90") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = { Text("添加动作", color = colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("动作名称") },
                    singleLine = true
                )
                Text("目标部位", color = colors.textSecondary, fontSize = 12.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MuscleGroup.trainableGroups.forEach { g ->
                        val active = g == selectedGroup
                        val gc = Color(g.colorHex)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) gc else gc.copy(alpha = 0.14f))
                                .clickable { selectedGroup = g }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = g.shortLabel,
                                color = if (active) Color.White else gc,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sets,
                        onValueChange = { sets = it.filter { c -> c.isDigit() } },
                        label = { Text("组数") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = restSec,
                        onValueChange = { restSec = it.filter { c -> c.isDigit() } },
                        label = { Text("间歇(秒)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        name,
                        selectedGroup,
                        sets.toIntOrNull() ?: 4,
                        restSec.toIntOrNull() ?: 90
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
            ) {
                Text("添加", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = colors.textSecondary)
            }
        }
    )
}
