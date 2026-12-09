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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

@Composable
fun PlanScreen(
    state: WorkoutState,
    onOpenSettings: () -> Unit,
    onAppliedToToday: () -> Unit
) {
    val colors = LocalGymColors.current
    val today = LocalDate.now()
    var currentMonth by remember { mutableStateOf(YearMonth.from(today)) }
    var selectedDate by remember { mutableStateOf(today) }
    var showExerciseEditor by remember { mutableStateOf(false) }
    var editingPlanExercise by remember { mutableStateOf<ExerciseItem?>(null) }

    var manageTemplatesMode by remember { mutableStateOf(false) }
    var editingTemplate by remember { mutableStateOf<WorkoutTemplate?>(null) }
    var showTemplateDialog by remember { mutableStateOf(false) }

    val selectedKey = selectedDate.toDateKey()
    val currentPlan = state.dayPlans[selectedKey]
    val focusGroup = currentPlan?.focusGroup ?: MuscleGroup.CHEST
    val planExercises = currentPlan?.exercises.orEmpty()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("训练计划", color = colors.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Default.Settings, contentDescription = "设置", tint = colors.textSecondary)
                }
            }
        }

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

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, colors.border, RoundedCornerShape(22.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${selectedDate.monthValue}月${selectedDate.dayOfMonth}日 安排",
                                color = colors.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (selectedDate == today) "今日排期会自动同步至「训练」页" else "点击模板或自定义动作排期",
                                color = colors.textSecondary,
                                fontSize = 11.5f.sp
                            )
                        }

                        if (currentPlan != null) {
                            TextButton(onClick = { WorkoutStore.deleteDayPlan(selectedKey) }) {
                                Text("清空", color = colors.textSecondary, fontSize = 12.sp)
                            }
                        }
                    }

                    // 1. 可自定义添加 / 编辑 / 删除的快捷模板区
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("快捷模板（点选套用）", color = colors.textSecondary, fontSize = 12.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (manageTemplatesMode) "完成管理" else "管理",
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { manageTemplatesMode = !manageTemplatesMode }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                                Text(
                                    text = "+ 新建模板",
                                    color = colors.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            editingTemplate = WorkoutTemplate(
                                                title = "",
                                                focus = if (focusGroup == MuscleGroup.REST) MuscleGroup.CHEST else focusGroup,
                                                exercises = planExercises.map {
                                                    it.copy(id = UUID.randomUUID().toString(), completedWarmupSets = 0, completedSets = 0)
                                                }
                                            )
                                            showTemplateDialog = true
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.templates, key = { it.id }) { tpl ->
                                val gc = Color(tpl.focus.colorHex)
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(gc.copy(alpha = 0.14f))
                                        .border(1.dp, gc.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                        .clickable {
                                            if (manageTemplatesMode) {
                                                editingTemplate = tpl
                                                showTemplateDialog = true
                                            } else {
                                                val fresh = tpl.exercises.map {
                                                    it.copy(id = UUID.randomUUID().toString(), completedWarmupSets = 0, completedSets = 0)
                                                }
                                                WorkoutStore.saveDayPlan(selectedKey, tpl.focus, fresh)
                                            }
                                        }
                                        .padding(horizontal = 11.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(tpl.title, color = gc, fontSize = 12.5f.sp, fontWeight = FontWeight.SemiBold)
                                    if (manageTemplatesMode) {
                                        Icon(Icons.Default.Edit, contentDescription = "编辑", tint = gc, modifier = Modifier.size(13.dp))
                                    }
                                }
                            }
                        }
                    }

                    // 2. 主练部位选择
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("主练部位", color = colors.textSecondary, fontSize = 12.sp)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(MuscleGroup.entries) { group ->
                                val active = currentPlan != null && focusGroup == group
                                val gc = Color(group.colorHex)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (active) gc else colors.surfaceElevated)
                                        .clickable {
                                            val newList = if (group == MuscleGroup.REST) emptyList() else planExercises
                                            WorkoutStore.saveDayPlan(selectedKey, group, newList)
                                        }
                                        .padding(horizontal = 11.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = group.label,
                                        color = if (active) Color.White else colors.textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    // 3. 动作列表与添加按钮
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "动作清单（${planExercises.size} 项）",
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(onClick = {
                            editingPlanExercise = null
                            showExerciseEditor = true
                        }) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("添加动作", color = colors.accent, fontSize = 12.5f.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    if (planExercises.isEmpty()) {
                        Text(
                            text = if (currentPlan?.focusGroup == MuscleGroup.REST) "已标记为休息日" else "暂无动作，可点上方模板或「添加动作」",
                            color = colors.textSecondary,
                            fontSize = 13.sp
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            planExercises.forEach { ex ->
                                val gc = Color(ex.muscleGroup.colorHex)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.surfaceElevated)
                                        .clickable {
                                            editingPlanExercise = ex
                                            showExerciseEditor = true
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(gc.copy(alpha = 0.2f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(ex.muscleGroup.shortLabel, color = gc, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Column {
                                            Text(ex.name, color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                            val desc = buildString {
                                                if (ex.totalWarmupSets > 0) append("热${ex.totalWarmupSets}组(${ex.warmupRestSeconds}s) · ")
                                                append("正${ex.totalSets}组(${ex.restSeconds}s)")
                                                ex.workingSets.firstOrNull()?.let { append(" · ${it.shortSummary()}") }
                                            }
                                            Text(desc, color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                        }
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                editingPlanExercise = ex
                                                showExerciseEditor = true
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = "编辑", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(
                                            onClick = {
                                                val updated = planExercises.filterNot { it.id == ex.id }
                                                WorkoutStore.saveDayPlan(selectedKey, focusGroup, updated)
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "删除", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }

                        if (selectedDate != today) {
                            OutlinedButton(
                                onClick = {
                                    currentPlan?.let {
                                        WorkoutStore.applyPlanToToday(it)
                                        onAppliedToToday()
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("同步此计划到今日训练", color = colors.accent, fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            Button(
                                onClick = onAppliedToToday,
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("去训练", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showExerciseEditor) {
        ExerciseEditorDialog(
            initial = editingPlanExercise,
            defaultGroup = if (focusGroup == MuscleGroup.REST) MuscleGroup.CHEST else focusGroup,
            onDismiss = {
                showExerciseEditor = false
                editingPlanExercise = null
            },
            onConfirm = { saved ->
                val targetFocus = if (currentPlan == null || focusGroup == MuscleGroup.REST) saved.muscleGroup else focusGroup
                val updatedList = if (editingPlanExercise == null) {
                    planExercises + saved
                } else {
                    planExercises.map { if (it.id == saved.id) saved else it }
                }
                WorkoutStore.saveDayPlan(selectedKey, targetFocus, updatedList)
                showExerciseEditor = false
                editingPlanExercise = null
            }
        )
    }

    if (showTemplateDialog && editingTemplate != null) {
        val isExisting = state.templates.any { it.id == editingTemplate!!.id }
        TemplateEditorDialog(
            initial = editingTemplate!!,
            isExisting = isExisting,
            onDismiss = {
                showTemplateDialog = false
                editingTemplate = null
            },
            onSave = { saved ->
                WorkoutStore.saveTemplate(saved)
                showTemplateDialog = false
                editingTemplate = null
            },
            onDelete = if (isExisting) {
                {
                    WorkoutStore.deleteTemplate(editingTemplate!!.id)
                    showTemplateDialog = false
                    editingTemplate = null
                }
            } else null
        )
    }
}

@Composable
private fun TemplateEditorDialog(
    initial: WorkoutTemplate,
    isExisting: Boolean,
    onDismiss: () -> Unit,
    onSave: (WorkoutTemplate) -> Unit,
    onDelete: (() -> Unit)?
) {
    val colors = LocalGymColors.current
    var title by remember { mutableStateOf(initial.title) }
    var focus by remember { mutableStateOf(initial.focus) }
    var exercises by remember { mutableStateOf(initial.exercises) }
    var showAddEx by remember { mutableStateOf(false) }
    var editingEx by remember { mutableStateOf<ExerciseItem?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (isExisting) "编辑快捷模板" else "新建快捷模板", color = colors.textPrimary, fontSize = 17.sp)
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("删除模板", color = colors.alertOrange, fontSize = 12.sp)
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("模板名称（如：推拉腿 A）") },
                    singleLine = true
                )

                Text("主练部位", color = colors.textSecondary, fontSize = 12.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MuscleGroup.trainableGroups.forEach { g ->
                        val active = g == focus
                        val gc = Color(g.colorHex)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) gc else gc.copy(alpha = 0.14f))
                                .clickable { focus = g }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(g.shortLabel, color = if (active) Color.White else gc, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("包含动作（${exercises.size} 项）", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = {
                        editingEx = null
                        showAddEx = true
                    }) {
                        Text("+ 加动作", color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (exercises.isEmpty()) {
                    Text("请至少添加一个动作", color = colors.textSecondary, fontSize = 12.sp)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        exercises.forEach { ex ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surfaceElevated)
                                    .clickable {
                                        editingEx = ex
                                        showAddEx = true
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${ex.name} · " + (if (ex.totalWarmupSets > 0) "热${ex.totalWarmupSets}+" else "") + "正${ex.totalSets}组",
                                    color = colors.textPrimary,
                                    fontSize = 12.5f.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { exercises = exercises.filterNot { it.id == ex.id } },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "移除", tint = colors.textSecondary, modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim().ifEmpty { "${focus.label}模板" }
                    onSave(initial.copy(title = cleanTitle, focus = focus, exercises = exercises))
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
            ) {
                Text("保存模板", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = colors.textSecondary)
            }
        }
    )

    if (showAddEx) {
        ExerciseEditorDialog(
            initial = editingEx,
            defaultGroup = focus,
            onDismiss = {
                showAddEx = false
                editingEx = null
            },
            onConfirm = { saved ->
                exercises = if (editingEx == null) {
                    exercises + saved
                } else {
                    exercises.map { if (it.id == saved.id) saved else it }
                }
                showAddEx = false
                editingEx = null
            }
        )
    }
}
