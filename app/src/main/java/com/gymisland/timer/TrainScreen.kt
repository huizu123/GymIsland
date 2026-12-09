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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
    var showEditorDialog by remember { mutableStateOf(false) }
    var editingExercise by remember { mutableStateOf<ExerciseItem?>(null) }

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
    val streakWeeks = remember(state.workoutLogs) { state.weeklyStreakCount() }
    val weekDaysTrained = remember(state.workoutLogs) { state.thisWeekTrainedDays() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 顶栏（日期 + 主练部位 + 连续打卡连胜徽章 + 设置）
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text(
                        text = "${today.monthValue}月${today.dayOfMonth}日 $weekday",
                        color = colors.textPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (todayFocus != null) {
                        val fc = Color(todayFocus.colorHex)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(fc.copy(alpha = 0.16f))
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                        ) {
                            Text(todayFocus.label, color = fc, fontSize = 11.5f.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    // Duolingo/Apple Fitness 风格连胜胶囊
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xFFF59E0B).copy(alpha = 0.15f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (streakWeeks > 0) "连胜${streakWeeks}周" else "本周${weekDaysTrained}天",
                            color = Color(0xFFD97706),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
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

        // PR 新纪录庆祝条（打破估算 1RM 时自动弹出）
        if (state.lastPrBanner != null) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFFF59E0B).copy(alpha = 0.16f))
                        .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .clickable { WorkoutStore.dismissPrBanner() }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(18.dp))
                        Text(
                            text = state.lastPrBanner,
                            color = colors.textPrimary,
                            fontSize = 12.5f.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Icon(Icons.Default.Close, contentDescription = "关闭", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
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

        // 今日总动作数 & 正式组数 & 今日容量吨位 概览卡
        item {
            WorkoutOverviewProgressCard(state = state)
        }

        // 核心计时主卡片 / 圆满完成庆祝卡
        item {
            if (state.phase == TimerPhase.COMPLETED) {
                WorkoutCompletedCard(
                    state = state,
                    onGoToLoad = onGoToLoad,
                    onRestart = { WorkoutStore.resetTodayWorkout() }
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
                    },
                    onEditCurrentExercise = {
                        editingExercise = state.currentExercise
                        showEditorDialog = true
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
                TextButton(onClick = {
                    editingExercise = null
                    showEditorDialog = true
                }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.accent)
                    Spacer(Modifier.width(4.dp))
                    Text("添加", color = colors.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // 动作列表（支持点击切换、点击铅笔编辑热身/逐组重量次数）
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
                onEdit = {
                    editingExercise = item
                    showEditorDialog = true
                },
                onDelete = { WorkoutStore.removeTodayExercise(item.id) }
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showEditorDialog) {
        ExerciseEditorDialog(
            initial = editingExercise,
            defaultGroup = todayFocus ?: MuscleGroup.CHEST,
            onDismiss = {
                showEditorDialog = false
                editingExercise = null
            },
            onConfirm = { saved ->
                if (editingExercise == null) {
                    WorkoutStore.addTodayExercise(saved)
                } else {
                    WorkoutStore.updateTodayExercise(saved)
                }
                showEditorDialog = false
                editingExercise = null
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
            "每一组坚持都在重塑更好的自己，摸鱼练打卡成功！",
            "计划全部圆满收工，好好拉伸补充蛋白质吧！"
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
            Box(modifier = Modifier.size(136.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val baseR = size.minDimension * 0.34f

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

                    val gold = Color(0xFFF59E0B)
                    drawRoundRect(gold, Offset(cx - 28f, cy - 30f), Size(56f, 40f), CornerRadius(14f, 14f))
                    drawArc(gold, 90f, 180f, false, Offset(cx - 42f, cy - 22f), Size(22f, 24f), style = Stroke(6f, cap = StrokeCap.Round))
                    drawArc(gold, -90f, 180f, false, Offset(cx + 20f, cy - 22f), Size(22f, 24f), style = Stroke(6f, cap = StrokeCap.Round))
                    drawRoundRect(gold, Offset(cx - 6f, cy + 8f), Size(12f, 16f), CornerRadius(4f, 4f))
                    drawRoundRect(gold, Offset(cx - 22f, cy + 22f), Size(44f, 10f), CornerRadius(6f, 6f))
                }
                Icon(Icons.Default.Star, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            }

            Spacer(Modifier.height(8.dp))
            Text("今日训练圆满结束！", color = colors.textPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(quote, color = colors.textSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                StatPill("完成动作", "${state.exercises.size} 项", colors.accent)
                StatPill("正式组数", "${state.totalCompletedSets} 组", colors.workingBlue)
                StatPill("总容量", formatTonnage(state.todayCompletedTonnageKg), Color(0xFFF59E0B))
            }

            Spacer(Modifier.height(20.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    modifier = Modifier.weight(1f).height(48.dp)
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
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = tint, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        Text(label, color = colors.textSecondary, fontSize = 10.5f.sp)
    }
}

@Composable
private fun WorkoutOverviewProgressCard(state: WorkoutState) {
    val colors = LocalGymColors.current
    val exProgress by animateFloatAsState(state.overallExerciseProgress, tween(350), label = "exProgress")
    val setProgress by animateFloatAsState(state.overallSetsProgress, tween(350), label = "setProgress")

    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.border, RoundedCornerShape(20.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("动作进度", color = colors.textSecondary, fontSize = 11.5f.sp)
                        Text(
                            "${state.completedExercisesCount}/${state.exercises.size}",
                            color = colors.textPrimary,
                            fontSize = 11.5f.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    SleekLinearBar(progress = exProgress, fillColor = colors.accent, trackColor = colors.trackBg)
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("正式组数", color = colors.textSecondary, fontSize = 11.5f.sp)
                        Text(
                            "${state.totalCompletedSets}/${state.totalPlannedSets}",
                            color = colors.textPrimary,
                            fontSize = 11.5f.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    SleekLinearBar(progress = setProgress, fillColor = colors.workingBlue, trackColor = colors.trackBg)
                }
            }

            if (state.todayCompletedTonnageKg > 0f) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("今日已累计正式组容量", color = colors.textSecondary, fontSize = 11.5f.sp)
                    Text(
                        text = formatTonnage(state.todayCompletedTonnageKg),
                        color = colors.accent,
                        fontSize = 12.5f.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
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
    onStop: () -> Unit,
    onEditCurrentExercise: () -> Unit
) {
    val colors = LocalGymColors.current
    val warmupAmber = Color(0xFFF59E0B)
    val ex = state.currentExercise
    val exName = ex?.name ?: "选择动作"
    val isWarmup = ex?.isCurrentlyWarmup ?: false
    val totalWarmup = ex?.totalWarmupSets ?: 0
    val completedWarmup = ex?.completedWarmupSets ?: 0
    val totalSets = ex?.totalSets ?: 4
    val completedSets = ex?.completedSets ?: 0
    val currentEntry = ex?.currentActiveSetEntry ?: SetEntry(20f, 10)
    val prevSession = remember(ex?.name, state.workoutLogs) {
        ex?.let { state.previousSessionFor(it.name) }
    }
    val plateHint = remember(currentEntry.weightKg) { suggestBarbellPlates(currentEntry.weightKg) }

    val ringProgress by animateFloatAsState(
        targetValue = when (state.phase) {
            TimerPhase.RESTING -> 1f - state.restProgressFraction
            TimerPhase.ALERTING -> 1f
            TimerPhase.WORKING -> (ex?.completedAllSets?.toFloat() ?: 0f) / (ex?.totalAllSets?.coerceAtLeast(1)?.toFloat() ?: 1f)
            TimerPhase.IDLE, TimerPhase.COMPLETED -> 0f
        },
        animationSpec = tween(260),
        label = "ringProgress"
    )

    val ringColor = when {
        state.phase == TimerPhase.ALERTING -> colors.alertOrange
        state.isCurrentSetWarmup || (state.phase != TimerPhase.RESTING && isWarmup) -> warmupAmber
        state.phase == TimerPhase.RESTING -> colors.accent
        state.phase == TimerPhase.WORKING -> colors.workingBlue
        else -> colors.accent.copy(alpha = 0.4f)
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
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 顶部动作名 + 状态徽章 + 编辑按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(exName, color = colors.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "编辑动作",
                            tint = colors.textSecondary,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { onEditCurrentExercise() }
                        )
                    }
                    val restMeta = if (totalWarmup > 0) {
                        "${ex?.muscleGroup?.label ?: ""} · 热身${ex?.warmupRestSeconds}s / 正式${ex?.restSeconds}s"
                    } else {
                        "${ex?.muscleGroup?.label ?: ""} · 间歇 ${ex?.restSeconds ?: 90}s"
                    }
                    Text(restMeta, color = colors.textSecondary, fontSize = 12.sp)
                }

                val statusLabel = when (state.phase) {
                    TimerPhase.RESTING -> if (state.isCurrentSetWarmup) "热身间歇" else "组间休息"
                    TimerPhase.ALERTING -> "时间到"
                    TimerPhase.WORKING -> if (isWarmup) "热身 ${completedWarmup + 1}/$totalWarmup" else "正式 ${completedSets + 1}/$totalSets"
                    TimerPhase.IDLE, TimerPhase.COMPLETED -> if (isWarmup) "准备热身" else "就绪"
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(ringColor.copy(alpha = 0.16f))
                        .padding(horizontal = 11.dp, vertical = 5.dp)
                ) {
                    Text(statusLabel, color = ringColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // 上个训练日正式组参考卡片（Strong / Hevy 风格）
            if (prevSession != null) {
                Spacer(Modifier.height(10.dp))
                val prevDate = parseDateKey(prevSession.dateKey)
                val setsDetail = if (prevSession.setRecords.isNotEmpty()) {
                    prevSession.setRecords.take(5).joinToString(" / ") { it.shortSummary() }
                } else {
                    "共 ${prevSession.completedSets} 组"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceElevated)
                        .padding(horizontal = 11.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "上次 (${prevDate.monthValue}/${prevDate.dayOfMonth}) · 正式 ${prevSession.completedSets} 组",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = setsDetail,
                            color = colors.textPrimary,
                            fontSize = 11.5f.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    if (prevSession.setRecords.isNotEmpty()) {
                        Text(
                            text = "套用",
                            color = colors.accent,
                            fontSize = 11.5f.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.accent.copy(alpha = 0.15f))
                                .clickable { WorkoutStore.applyPreviousSessionToCurrent() }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // 环形倒计时主盘
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(164.dp)) {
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
                        else -> formatCountdown((ex?.currentActiveRestSeconds ?: 90) * 1000L)
                    }
                    Text(
                        text = timeStr,
                        color = if (state.phase == TimerPhase.ALERTING) colors.alertOrange else colors.textPrimary,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = when (state.phase) {
                            TimerPhase.RESTING -> if (state.isCurrentSetWarmup) "热身倒计时" else "正式组倒计时"
                            TimerPhase.ALERTING -> "准备下一组"
                            TimerPhase.WORKING -> if (isWarmup) "热身组进行中" else "正式组进行中"
                            TimerPhase.IDLE, TimerPhase.COMPLETED -> if (isWarmup) "热身间歇" else "默认间歇"
                        },
                        color = colors.textSecondary,
                        fontSize = 11.5f.sp
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // 当前组重量 × 次数实时快捷微调条（单拇指操作）
            if (ex != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isWarmup) "热身第 ${completedWarmup + 1} 组" else "正式第 ${completedSets + 1} 组",
                            color = if (isWarmup) warmupAmber else colors.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        // 若上个训练日有同序正式组数据，显示轻量对比
                        if (!isWarmup && prevSession != null) {
                            val prevSameSet = prevSession.setRecords.getOrNull(completedSets)
                            if (prevSameSet != null) {
                                Text(
                                    text = "上次同组 ${prevSameSet.shortSummary()}",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 重量微调
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            InlineStepBtn("-") {
                                WorkoutStore.updateCurrentSetWeightReps(
                                    (currentEntry.weightKg - 2.5f).coerceAtLeast(0f),
                                    currentEntry.reps
                                )
                            }
                            Text(
                                text = if (currentEntry.weightKg <= 0f) "自重" else "${formatWeight(currentEntry.weightKg)} kg",
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            InlineStepBtn("+") {
                                WorkoutStore.updateCurrentSetWeightReps(
                                    (currentEntry.weightKg + 2.5f).coerceAtMost(500f),
                                    currentEntry.reps
                                )
                            }
                        }

                        // 次数微调
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            InlineStepBtn("-") {
                                WorkoutStore.updateCurrentSetWeightReps(
                                    currentEntry.weightKg,
                                    (currentEntry.reps - 1).coerceAtLeast(1)
                                )
                            }
                            Text(
                                text = "${currentEntry.reps} 次",
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            InlineStepBtn("+") {
                                WorkoutStore.updateCurrentSetWeightReps(
                                    currentEntry.weightKg,
                                    (currentEntry.reps + 1).coerceAtMost(200)
                                )
                            }
                        }
                    }

                    if (plateHint != null) {
                        Text(
                            text = "配重：$plateHint",
                            color = colors.textSecondary,
                            fontSize = 10.5f.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // 分段进度条（左侧琥珀色=热身组，右侧主题色=正式组）
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                for (w in 1..totalWarmup) {
                    val segColor = when {
                        w <= completedWarmup -> warmupAmber
                        state.phase == TimerPhase.WORKING && isWarmup && w == completedWarmup + 1 -> warmupAmber.copy(alpha = 0.5f)
                        else -> warmupAmber.copy(alpha = 0.2f)
                    }
                    Box(
                        modifier = Modifier
                            .weight(0.75f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(segColor)
                    )
                }
                for (i in 1..totalSets) {
                    val segColor = when {
                        i <= completedSets -> colors.accent
                        state.phase == TimerPhase.WORKING && !isWarmup && i == completedSets + 1 -> colors.workingBlue.copy(alpha = 0.65f)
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

            Spacer(Modifier.height(16.dp))

            // 底部主操作按钮区
            when (state.phase) {
                TimerPhase.IDLE, TimerPhase.COMPLETED -> {
                    Button(
                        onClick = onStartWorkout,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isWarmup) "开始热身训练" else "开始训练", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }

                TimerPhase.WORKING -> {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isWarmup) warmupAmber else colors.accent,
                                contentColor = if (isWarmup) Color.White else colors.onAccent
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f).height(50.dp)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isWarmup) "完成热身 · 休${ex?.warmupRestSeconds ?: 45}s" else "完成正式组 · 休${ex?.restSeconds ?: 90}s",
                                fontSize = 14.5f.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                TimerPhase.RESTING -> {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { onAdjustSec(-15) },
                            shape = RoundedCornerShape(13.dp),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.weight(0.75f).height(46.dp)
                        ) {
                            Text("-15s", color = colors.textPrimary, fontSize = 12.5f.sp)
                        }
                        Button(
                            onClick = onNextSet,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                            shape = RoundedCornerShape(13.dp),
                            modifier = Modifier.weight(1.35f).height(46.dp)
                        ) {
                            Text("跳过 · 下组", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onAdjustSec(15) },
                            shape = RoundedCornerShape(13.dp),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.weight(0.75f).height(46.dp)
                        ) {
                            Text("+15s", color = colors.textPrimary, fontSize = 12.5f.sp)
                        }
                        OutlinedButton(
                            onClick = { onAdjustSec(30) },
                            shape = RoundedCornerShape(13.dp),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.weight(0.75f).height(46.dp)
                        ) {
                            Text("+30s", color = colors.textPrimary, fontSize = 12.5f.sp)
                        }
                    }
                }

                TimerPhase.ALERTING -> {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { onAdjustSec(15) },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.height(50.dp)
                        ) {
                            Text("+15s", color = colors.textPrimary, fontSize = 14.sp)
                        }
                        Button(
                            onClick = onNextSet,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.alertOrange, contentColor = Color.White),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f).height(50.dp)
                        ) {
                            Text("开始下一组", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineStepBtn(symbol: String, onClick: () -> Unit) {
    val colors = LocalGymColors.current
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(colors.surface)
            .border(1.dp, colors.border, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(symbol, color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ExerciseProgressRow(
    item: ExerciseItem,
    selected: Boolean,
    canDelete: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = LocalGymColors.current
    val groupColor = Color(item.muscleGroup.colorHex)
    val progress = (item.completedSets.toFloat() / item.totalSets.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val firstWork = item.workingSets.firstOrNull()?.shortSummary() ?: ""

    Card(
        colors = CardDefaults.cardColors(containerColor = if (selected) colors.surfaceElevated else colors.surface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) colors.accent else colors.border,
                shape = RoundedCornerShape(18.dp)
            )
            .clickable { onSelect() }
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(groupColor.copy(alpha = 0.18f))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(item.muscleGroup.shortLabel, color = groupColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Column {
                        Text(item.name, color = colors.textPrimary, fontSize = 14.5f.sp, fontWeight = FontWeight.SemiBold)
                        val detail = buildString {
                            if (item.totalWarmupSets > 0) append("热${item.completedWarmupSets}/${item.totalWarmupSets}(${item.warmupRestSeconds}s) · ")
                            append("正${item.completedSets}/${item.totalSets}(${item.restSeconds}s)")
                            if (firstWork.isNotEmpty()) append(" · $firstWork")
                        }
                        Text(detail, color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "编辑", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                    }
                    if (canDelete) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "删除", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            SleekLinearBar(
                progress = progress,
                fillColor = if (item.isDone) Color(0xFF22C55E) else if (selected) colors.accent else groupColor,
                trackColor = colors.trackBg
            )
        }
    }
}
