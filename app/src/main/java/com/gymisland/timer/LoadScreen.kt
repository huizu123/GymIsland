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
import androidx.compose.material.icons.filled.Edit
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
    var useGanttTimeline by remember { mutableStateOf(true) }
    var showAddLogDialog by remember { mutableStateOf(false) }
    var editingLogPair by remember { mutableStateOf<Pair<Int, WorkoutLogEntry>?>(null) }

    val multiplier = if (rangeWeekly) 1 else 4

    // 计算选定范围（近7天 或 本月）的复合负荷统计（有效正式组数 + 总容量吨位 + 总次数）
    val loadStatsByGroup = remember(state.workoutLogs, rangeWeekly, currentMonth) {
        val startDate = if (rangeWeekly) today.minusDays(6) else currentMonth.atDay(1)
        val endDate = if (rangeWeekly) today else currentMonth.atEndOfMonth()
        computeGroupLoadStats(state.workoutLogs, startDate, endDate, multiplier)
    }

    val totalWorkingSets = loadStatsByGroup.values.sumOf { it.workingSets }
    val totalReps = loadStatsByGroup.values.sumOf { it.totalReps }
    val totalTonnageKg = loadStatsByGroup.values.sumOf { it.tonnageKg.toDouble() }.toFloat()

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

        // 1. 3D 肌群负荷热力图 + 复合容量指标 + 文献科学建议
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
                            Text("复合负荷与肌群热力图", color = colors.textPrimary, fontSize = 15.5f.sp, fontWeight = FontWeight.Bold)
                            Text("结合重量 × 次数 × 正式组数综合评估", color = colors.textSecondary, fontSize = 11.5f.sp)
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

                    // 三联核心 KPI（总容量吨位 / 正式组数 / 总次数）
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LoadKpiTile("容量负荷", formatTonnage(totalTonnageKg), colors.accent, Modifier.weight(1f))
                        LoadKpiTile("正式组数", "$totalWorkingSets 组", colors.workingBlue, Modifier.weight(1f))
                        LoadKpiTile("累计次数", "$totalReps 次", Color(0xFFF59E0B), Modifier.weight(1f))
                    }

                    // 精致 3D 正背面人体肌群负荷图
                    MuscleBodyHeatmap(
                        loadStatsByGroup = loadStatsByGroup,
                        multiplier = multiplier
                    )

                    Spacer(Modifier.height(2.dp))

                    // 各部位复合负荷条（正式组数 + 吨位容量 + 状态评价）
                    MuscleGroup.trainableGroups.forEach { group ->
                        val stat = loadStatsByGroup[group]
                        val sets = stat?.workingSets ?: 0
                        val tonnage = stat?.tonnageKg ?: 0f
                        val score = stat?.compositeScore ?: 0f
                        val recMin = group.weeklyOptMin * multiplier
                        val recMax = group.weeklyOptMax * multiplier
                        val groupColor = Color(group.colorHex)

                        val (statusText, statusColor) = when {
                            sets == 0 -> "未练" to colors.textSecondary
                            score < 0.45f -> "偏低" to Color(0xFF38BDF8)
                            score <= 1.05f -> "最佳" to Color(0xFF22C55E)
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
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.width(34.dp)
                                )
                                SleekLinearBar(
                                    progress = score.coerceIn(0f, 1f),
                                    fillColor = if (score > 1.05f) Color(0xFFFF5722) else groupColor,
                                    trackColor = colors.trackBg,
                                    modifier = Modifier.weight(1f)
                                )
                                Column(horizontalAlignment = Alignment.End, modifier = Modifier.width(74.dp)) {
                                    Text(
                                        text = "${sets}组/${recMin}-${recMax}",
                                        color = colors.textPrimary,
                                        fontSize = 10.5f.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = if (tonnage > 0f) formatTonnage(tonnage) else "自重/未录",
                                        color = colors.textSecondary,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .width(36.dp)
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

                    // 运动科学文献复合负荷简注
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceElevated)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = if (rangeWeekly) {
                                "负荷模型依据：综合「有效正式组数 (Hard Sets)」与「容量负荷 Tonnage = 组数×次数×重量」（热身组不计入正式刺激组）。大肌群建议每周 10–20 组、中小肌群 6–16 组，配合每周稳步提升总吨位实现渐进超负荷（参考 Schoenfeld 2017、Baz-Valle 2018/2022、Pelland 2025 及 Haff 2010）。"
                            } else {
                                "月度负荷建议（按 4 周计）：大肌群每月 40–80 正式组、中小肌群 24–64 正式组，同时观察月度总吨位是否稳步攀升；单次同肌群超过 10 组后边际收益递减，建议每周分 2 次练并保持规律恢复。"
                            },
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }

        // 2. 月度甘特时间轴 / 传统月历 切换条 + 日历卡
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("月度训练轨迹", color = colors.textPrimary, fontSize = 15.5f.sp, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.surface)
                            .border(1.dp, colors.border, RoundedCornerShape(999.dp))
                            .padding(3.dp)
                    ) {
                        ScopeChip("甘特进度", useGanttTimeline) { useGanttTimeline = true }
                        ScopeChip("月历", !useGanttTimeline) { useGanttTimeline = false }
                    }
                }

                if (useGanttTimeline) {
                    WorkoutGanttTimelineCard(
                        yearMonth = currentMonth,
                        selectedDate = selectedDate,
                        workoutLogs = state.workoutLogs,
                        dayPlans = state.dayPlans,
                        onMonthChange = { currentMonth = it },
                        onSelectDate = { selectedDate = it }
                    )
                } else {
                    WorkoutMonthCalendar(
                        yearMonth = currentMonth,
                        selectedDate = selectedDate,
                        workoutLogs = state.workoutLogs,
                        dayPlans = state.dayPlans,
                        onMonthChange = { currentMonth = it },
                        onSelectDate = { selectedDate = it }
                    )
                }
            }
        }

        // 3. 选中日期详情卡（支持查看每组重量×次数、编辑、删除、补录）
        item {
            EditableDateLoadCard(
                date = selectedDate,
                today = today,
                logs = state.workoutLogs[selectedDate.toDateKey()].orEmpty(),
                plan = state.dayPlans[selectedDate.toDateKey()],
                onAddLogClick = { showAddLogDialog = true },
                onEditLogClick = { idx, entry -> editingLogPair = idx to entry }
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showAddLogDialog) {
        LogEntryEditorDialog(
            initial = null,
            onDismiss = { showAddLogDialog = false },
            onConfirm = { name, group, sets, weight, reps ->
                WorkoutStore.addManualLogEntry(selectedDate.toDateKey(), name, group, sets, weight, reps)
                showAddLogDialog = false
            }
        )
    }

    editingLogPair?.let { (idx, entry) ->
        LogEntryEditorDialog(
            initial = entry,
            onDismiss = { editingLogPair = null },
            onConfirm = { name, group, sets, weight, reps ->
                val updated = entry.copy(
                    exerciseName = name.trim().ifEmpty { entry.exerciseName },
                    muscleGroup = group,
                    completedSets = sets,
                    setRecords = List(sets) { SetEntry(weight, reps) }
                )
                WorkoutStore.updateLogEntry(selectedDate.toDateKey(), idx, updated)
                editingLogPair = null
            }
        )
    }
}

@Composable
private fun LoadKpiTile(label: String, value: String, tint: Color, modifier: Modifier = Modifier) {
    val colors = LocalGymColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceElevated)
            .padding(vertical = 9.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = tint, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        Spacer(Modifier.height(2.dp))
        Text(label, color = colors.textSecondary, fontSize = 11.sp)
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
    onAddLogClick: () -> Unit,
    onEditLogClick: (Int, WorkoutLogEntry) -> Unit
) {
    val colors = LocalGymColors.current
    val isFuture = date.isAfter(today)
    val dateKey = date.toDateKey()
    val dayTonnage = logs.sumOf { it.volumeLoadKg.toDouble() }.toFloat()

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
                        logs.isNotEmpty() && !isFuture -> {
                            val setsSum = logs.sumOf { it.completedSets }
                            "正式 $setsSum 组" + if (dayTonnage > 0f) " · 容量 ${formatTonnage(dayTonnage)}" else ""
                        }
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
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceElevated)
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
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
                                Column {
                                    Text(entry.exerciseName, color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    if (entry.volumeLoadKg > 0f) {
                                        Text(
                                            "容量 ${formatTonnage(entry.volumeLoadKg)} · e1RM ${formatWeight(entry.bestEstimated1RM)}kg",
                                            color = colors.textSecondary,
                                            fontSize = 10.5f.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                StepperButton("-") {
                                    WorkoutStore.updateLogEntrySets(dateKey, idx, entry.completedSets - 1)
                                }
                                Text(
                                    text = "${entry.completedSets}组",
                                    color = colors.accent,
                                    fontSize = 12.5f.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                StepperButton("+") {
                                    WorkoutStore.updateLogEntrySets(dateKey, idx, entry.completedSets + 1)
                                }
                                IconButton(
                                    onClick = { onEditLogClick(idx, entry) },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "修改重量次数", tint = colors.textSecondary, modifier = Modifier.size(15.dp))
                                }
                                IconButton(
                                    onClick = { WorkoutStore.deleteLogEntry(dateKey, idx) },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "删除记录", tint = colors.textSecondary, modifier = Modifier.size(15.dp))
                                }
                            }
                        }

                        if (entry.setRecords.isNotEmpty()) {
                            Text(
                                text = "正式：" + entry.setRecords.joinToString(" / ") { it.shortSummary() },
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        if (entry.warmupRecords.isNotEmpty()) {
                            Text(
                                text = "热身：" + entry.warmupRecords.joinToString(" / ") { it.shortSummary() },
                                color = Color(0xFFD97706).copy(alpha = 0.85f),
                                fontSize = 10.5f.sp,
                                fontFamily = FontFamily.Monospace
                            )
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
                                text = (if (ex.totalWarmupSets > 0) "热${ex.totalWarmupSets}+" else "") + "正${ex.totalSets}组",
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
private fun LogEntryEditorDialog(
    initial: WorkoutLogEntry?,
    onDismiss: () -> Unit,
    onConfirm: (String, MuscleGroup, Int, Float, Int) -> Unit
) {
    val colors = LocalGymColors.current
    var name by remember { mutableStateOf(initial?.exerciseName ?: "") }
    var group by remember { mutableStateOf(initial?.muscleGroup ?: MuscleGroup.CHEST) }
    var setsText by remember { mutableStateOf((initial?.completedSets ?: 4).toString()) }
    var weightText by remember {
        val w = initial?.setRecords?.firstOrNull()?.weightKg ?: 40f
        mutableStateOf(formatWeight(w))
    }
    var repsText by remember {
        val r = initial?.setRecords?.firstOrNull()?.reps ?: 10
        mutableStateOf(r.toString())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = { Text(if (initial == null) "补录训练记录" else "修正训练记录", color = colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("动作名称（如：杠铃卧推）") },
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
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = setsText,
                        onValueChange = { setsText = it.filter { c -> c.isDigit() } },
                        label = { Text("正式组数") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = weightText,
                        onValueChange = { weightText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("重量(kg)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = repsText,
                        onValueChange = { repsText = it.filter { c -> c.isDigit() } },
                        label = { Text("次数") },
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
                        group,
                        (setsText.toIntOrNull() ?: 4).coerceIn(1, 50),
                        (weightText.toFloatOrNull() ?: 0f).coerceIn(0f, 500f),
                        (repsText.toIntOrNull() ?: 10).coerceIn(1, 200)
                    )
                },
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
