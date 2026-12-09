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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
    var showAddLogDialog by remember { mutableStateOf(false) }

    val multiplier = if (rangeWeekly) 1 else 4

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

        // 1. 人体肌群负荷示意图 + 部位容量强度与文献建议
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
                            Text("部位容量与负荷图", color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text("累计完成 $totalVolumeSets 组", color = colors.textSecondary, fontSize = 12.sp)
                        }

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

                    // 正背面人体肌群负荷热力示意图
                    MuscleBodyHeatmap(
                        volumeByGroup = volumeByGroup,
                        multiplier = multiplier
                    )

                    Spacer(Modifier.height(2.dp))

                    // 各部位进度条 + 文献建议范围
                    MuscleGroup.trainableGroups.forEach { group ->
                        val sets = volumeByGroup[group] ?: 0
                        val recMin = group.weeklyOptMin * multiplier
                        val recMax = group.weeklyOptMax * multiplier
                        val frac = (sets.toFloat() / recMax.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                        val groupColor = Color(group.colorHex)

                        val (statusText, statusColor) = when {
                            sets == 0 -> "未练" to colors.textSecondary
                            sets < recMin -> "偏低" to Color(0xFFF59E0B)
                            sets <= recMax -> "最佳" to Color(0xFF22C55E)
                            else -> "偏高" to Color(0xFFFF5722)
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                    fillColor = if (sets > recMax) Color(0xFFFF5722) else groupColor,
                                    trackColor = colors.trackBg,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${sets}/${recMin}-${recMax}组",
                                    color = colors.textPrimary,
                                    fontSize = 11.5f.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                Box(
                                    modifier = Modifier
                                        .width(38.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(statusColor.copy(alpha = 0.16f))
                                        .padding(vertical = 2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = statusText,
                                        color = statusColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    // 运动科学文献容量建议简注
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceElevated)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = if (rangeWeekly) {
                                "科学建议（周容量）：大肌群（胸/背/腿）每周 10–20 组、中小肌群（肩/臂/核）每周 6–16 组为高效增肌区间；每周 4 组为最低有效门槛，超过 20 组后边际收益递减且恢复压力上升（依据 Schoenfeld 2017、Baz-Valle 2022、Pelland 2025 荟萃分析及 ACSM 2026 指南）。"
                            } else {
                                "科学建议（月容量，按 4 周计）：大肌群每月 40–80 组、中小肌群每月 24–64 组为高效增肌区间；建议每肌群每周分散至 2 次训练，单次同肌群不超过 10 组以保证动作质量与恢复（依据 Pelland 2025 及 ACSM 2026 指南）。"
                            },
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }

        // 2. 统一月历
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

        // 3. 选中日期详情卡（支持增减修改、删除误点记录、手动补录）
        item {
            EditableDateLoadCard(
                date = selectedDate,
                today = today,
                logs = state.workoutLogs[selectedDate.toDateKey()].orEmpty(),
                plan = state.dayPlans[selectedDate.toDateKey()],
                onAddLogClick = { showAddLogDialog = true }
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showAddLogDialog) {
        AddManualLogDialog(
            onDismiss = { showAddLogDialog = false },
            onConfirm = { name, group, sets ->
                WorkoutStore.addManualLogEntry(selectedDate.toDateKey(), name, group, sets)
                showAddLogDialog = false
            }
        )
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
private fun EditableDateLoadCard(
    date: LocalDate,
    today: LocalDate,
    logs: List<WorkoutLogEntry>,
    plan: DayPlan?,
    onAddLogClick: () -> Unit
) {
    val colors = LocalGymColors.current
    val isFuture = date.isAfter(today)
    val dateKey = date.toDateKey()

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
                Column {
                    Text(
                        text = "${date.monthValue}月${date.dayOfMonth}日",
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    val tag = when {
                        logs.isNotEmpty() && !isFuture -> "已完成 · 共 ${logs.sumOf { it.completedSets }} 组（可点击 +/- 修正）"
                        plan != null -> "已排计划 · ${plan.focusGroup.label}"
                        else -> "暂无记录"
                    }
                    Text(tag, color = colors.textSecondary, fontSize = 11.5f.sp)
                }

                if (!isFuture) {
                    TextButton(onClick = onAddLogClick) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("补录", color = colors.accent, fontSize = 12.5f.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (logs.isNotEmpty() && !isFuture) {
                logs.forEachIndexed { idx, entry ->
                    val gc = Color(entry.muscleGroup.colorHex)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceElevated)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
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
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(gc)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(entry.muscleGroup.shortLabel, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(entry.exerciseName, color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }

                        // 快速 - / + 修改组数 + 删除误点记录
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StepperButton("-") {
                                WorkoutStore.updateLogEntrySets(dateKey, idx, entry.completedSets - 1)
                            }
                            Text(
                                text = "${entry.completedSets}组",
                                color = colors.accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            StepperButton("+") {
                                WorkoutStore.updateLogEntrySets(dateKey, idx, entry.completedSets + 1)
                            }
                            IconButton(
                                onClick = { WorkoutStore.deleteLogEntry(dateKey, idx) },
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "删除记录",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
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
                Text("当天暂无训练记录或计划，可点右上角「补录」或在「计划」页排期", color = colors.textSecondary, fontSize = 12.5f.sp)
            }
        }
    }
}

@Composable
private fun StepperButton(symbol: String, onClick: () -> Unit) {
    val colors = LocalGymColors.current
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(colors.surface)
            .border(1.dp, colors.border, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(symbol, color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AddManualLogDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, MuscleGroup, Int) -> Unit
) {
    val colors = LocalGymColors.current
    var name by remember { mutableStateOf("") }
    var group by remember { mutableStateOf(MuscleGroup.CHEST) }
    var sets by remember { mutableStateOf("4") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = { Text("补录训练记录", color = colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("动作名称（如：引体向上）") },
                    singleLine = true
                )
                Text("训练部位", color = colors.textSecondary, fontSize = 12.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MuscleGroup.trainableGroups.forEach { g ->
                        val active = g == group
                        val gc = Color(g.colorHex)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) gc else gc.copy(alpha = 0.14f))
                                .clickable { group = g }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(g.shortLabel, color = if (active) Color.White else gc, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                OutlinedTextField(
                    value = sets,
                    onValueChange = { sets = it.filter { c -> c.isDigit() } },
                    label = { Text("完成组数") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, group, sets.toIntOrNull() ?: 4) },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
            ) {
                Text("保存", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = colors.textSecondary)
            }
        }
    )
}
