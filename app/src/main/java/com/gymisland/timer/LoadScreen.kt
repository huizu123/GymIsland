package com.gymisland.timer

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun LoadScreen(
    state: WorkoutState,
    onOpenSettings: () -> Unit
) {
    val colors = LocalGymColors.current
    val today = LocalDate.now()
    var currentMonth by remember { mutableStateOf(YearMonth.from(today)) }
    var selectedDate by remember { mutableStateOf(today) }
    var rangeWeekly by remember { mutableStateOf(true) }

    // 计算选定范围（近7天 或 当前月）各部位总组数容量
    val volumeByGroup = remember(state.workoutLogs, rangeWeekly, currentMonth) {
        val result = MuscleGroup.trainableGroups.associateWith { 0 }.toMutableMap()
        val startDate = if (rangeWeekly) today.minusDays(6) else currentMonth.atDay(1)
        val endDate = if (rangeWeekly) today else currentMonth.atEndOfMonth()

        state.workoutLogs.forEach { (dateKey, entries) ->
            val d = parseDateKey(dateKey)
            if (!d.isBefore(startDate) && !d.isAfter(endDate)) {
                entries.forEach { entry ->
                    if (result.containsKey(entry.muscleGroup)) {
                        result[entry.muscleGroup] = (result[entry.muscleGroup] ?: 0) + entry.completedSets
                    }
                }
            }
        }
        result
    }

    val totalVolumeSets = volumeByGroup.values.sum()
    val maxTargetSets = if (rangeWeekly) 16 else 48

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 顶栏
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("训练负荷", color = colors.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Default.Settings, contentDescription = "设置", tint = colors.textSecondary)
                }
            }
        }

        // 身体各部位容量与强度概览卡
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, colors.border, RoundedCornerShape(22.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("部位容量强度", color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text("累计完成 $totalVolumeSets 组", color = colors.textSecondary, fontSize = 12.sp)
                        }

                        // 近7天 / 本月 切换胶囊
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(colors.surfaceElevated)
                                .padding(3.dp)
                        ) {
                            ScopeChip("近7天", rangeWeekly) { rangeWeekly = true }
                            ScopeChip("本月", !rangeWeekly) { rangeWeekly = false }
                        }
                    }

                    MuscleGroup.trainableGroups.forEach { group ->
                        val sets = volumeByGroup[group] ?: 0
                        val frac = (sets.toFloat() / maxTargetSets.toFloat()).coerceIn(0f, 1f)
                        val groupColor = Color(group.colorHex)
                        val intensityText = when {
                            sets == 0 -> "未练"
                            frac < 0.35f -> "轻度"
                            frac < 0.75f -> "适中"
                            else -> "高强度"
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = group.label,
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.width(34.dp)
                            )
                            SleekLinearBar(
                                progress = frac,
                                fillColor = groupColor,
                                trackColor = colors.trackBg,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${sets}组",
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.width(36.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .width(46.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (sets > 0) groupColor.copy(alpha = 0.16f) else colors.trackBg)
                                    .padding(vertical = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = intensityText,
                                    color = if (sets > 0) groupColor else colors.textSecondary,
                                    fontSize = 10.5f.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

        // 统一月历（已完成=实色，未来已排计划=褪色）
        item {
            WorkoutMonthCalendar(
                yearMonth = currentMonth,
                selectedDate = selectedDate,
                workoutLogs = state.workoutLogs,
                dayPlans = state.dayPlans,
                onMonthChange = { currentMonth = it },
                onSelectDate = { selectedDate = it }
            )
        }

        // 选中日期详情卡（支持查看历史实况 或 未来计划预览）
        item {
            SelectedDateLoadDetailCard(
                date = selectedDate,
                today = today,
                logs = state.workoutLogs[selectedDate.toDateKey()].orEmpty(),
                plan = state.dayPlans[selectedDate.toDateKey()]
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun ScopeChip(text: String, active: Boolean, onClick: () -> Unit) {
    val colors = LocalGymColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) colors.accent else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = if (active) colors.onAccent else colors.textSecondary,
            fontSize = 11.5f.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SelectedDateLoadDetailCard(
    date: LocalDate,
    today: LocalDate,
    logs: List<WorkoutLogEntry>,
    plan: DayPlan?
) {
    val colors = LocalGymColors.current
    val isFuture = date.isAfter(today)

    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.border, RoundedCornerShape(20.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${date.monthValue}月${date.dayOfMonth}日",
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                val tag = when {
                    logs.isNotEmpty() && !isFuture -> "已完成 · 共 ${logs.sumOf { it.completedSets }} 组"
                    plan != null -> "已排计划 · ${plan.focusGroup.label}"
                    else -> "无记录"
                }
                Text(tag, color = colors.textSecondary, fontSize = 12.sp)
            }

            if (logs.isNotEmpty() && !isFuture) {
                logs.forEach { entry ->
                    val gc = Color(entry.muscleGroup.colorHex)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(gc)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(entry.muscleGroup.shortLabel, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(entry.exerciseName, color = colors.textPrimary, fontSize = 14.sp)
                        }
                        Text(
                            "${entry.completedSets} 组",
                            color = colors.accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            } else if (plan != null) {
                if (plan.focusGroup == MuscleGroup.REST && plan.exercises.isEmpty()) {
                    Text("安排为休息恢复日", color = colors.textSecondary, fontSize = 13.sp)
                } else {
                    plan.exercises.forEach { ex ->
                        val gc = Color(ex.muscleGroup.colorHex)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(gc.copy(alpha = 0.22f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(ex.muscleGroup.shortLabel, color = gc.copy(alpha = 0.85f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                                Text(ex.name, color = colors.textSecondary, fontSize = 14.sp)
                            }
                            Text(
                                "${ex.totalSets} 组 · ${ex.restSeconds}s",
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            } else {
                Text("当天暂无训练记录或计划，可在「计划」页排期", color = colors.textSecondary, fontSize = 13.sp)
            }
        }
    }
}
