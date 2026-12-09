package com.gymisland.timer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import java.util.UUID

/**
 * 通用动作编辑器（支持热身组、独立热身间歇、每组独立重量与次数、一键同步、杠铃配重提示）
 */
@Composable
fun ExerciseEditorDialog(
    initial: ExerciseItem?,
    defaultGroup: MuscleGroup,
    onDismiss: () -> Unit,
    onConfirm: (ExerciseItem) -> Unit
) {
    val colors = LocalGymColors.current
    val warmupAmber = Color(0xFFF59E0B)

    var name by remember { mutableStateOf(initial?.name ?: "") }
    var group by remember { mutableStateOf(initial?.muscleGroup ?: defaultGroup) }
    var warmupRestText by remember { mutableStateOf((initial?.warmupRestSeconds ?: 45).toString()) }
    var workingRestText by remember { mutableStateOf((initial?.restSeconds ?: 90).toString()) }

    var warmupSets by remember {
        mutableStateOf(initial?.warmupSets ?: listOf(SetEntry(20f, 12)))
    }
    var workingSets by remember {
        mutableStateOf(
            initial?.workingSets?.takeIf { it.isNotEmpty() }
                ?: List(4) { SetEntry(40f, 10) }
        )
    }

    val previewWeight = workingSets.firstOrNull()?.weightKg ?: 0f
    val plateHint = remember(previewWeight) { suggestBarbellPlates(previewWeight) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Text(
                text = if (initial == null) "添加动作" else "编辑动作配置",
                color = colors.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("动作名称（如：杠铃卧推）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("训练部位", color = colors.textSecondary, fontSize = 12.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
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
                            Text(
                                g.shortLabel,
                                color = if (active) Color.White else gc,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // 独立间歇时长设置（热身间歇 vs 正式间歇）
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = warmupRestText,
                        onValueChange = { warmupRestText = it.filter { c -> c.isDigit() } },
                        label = { Text("热身休息(秒)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = workingRestText,
                        onValueChange = { workingRestText = it.filter { c -> c.isDigit() } },
                        label = { Text("正式休息(秒)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                // === 热身组逐组配置 ===
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "热身组（${warmupSets.size} 组）",
                        color = warmupAmber,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        MiniRoundBtn("-") {
                            if (warmupSets.isNotEmpty()) warmupSets = warmupSets.dropLast(1)
                        }
                        MiniRoundBtn("+") {
                            if (warmupSets.size < 5) {
                                val next = warmupSets.lastOrNull() ?: SetEntry(20f, 12)
                                warmupSets = warmupSets + next
                            }
                        }
                    }
                }

                if (warmupSets.isEmpty()) {
                    Text("无热身组（点右侧 + 添加）", color = colors.textSecondary, fontSize = 11.5f.sp)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        warmupSets.forEachIndexed { idx, entry ->
                            SetEntryEditRow(
                                tag = "热${idx + 1}",
                                tagColor = warmupAmber,
                                entry = entry,
                                onChange = { updated ->
                                    warmupSets = warmupSets.toMutableList().apply { this[idx] = updated }
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))

                // === 正式组逐组配置 ===
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "正式组（${workingSets.size} 组）",
                        color = colors.accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (workingSets.size > 1) {
                            Text(
                                text = "同步第1组",
                                color = colors.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(colors.accent.copy(alpha = 0.14f))
                                    .clickable {
                                        val first = workingSets.first()
                                        workingSets = List(workingSets.size) { first }
                                    }
                                    .padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                        MiniRoundBtn("-") {
                            if (workingSets.size > 1) workingSets = workingSets.dropLast(1)
                        }
                        MiniRoundBtn("+") {
                            if (workingSets.size < 12) {
                                val next = workingSets.lastOrNull() ?: SetEntry(40f, 10)
                                workingSets = workingSets + next
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    workingSets.forEachIndexed { idx, entry ->
                        SetEntryEditRow(
                            tag = "正${idx + 1}",
                            tagColor = colors.accent,
                            entry = entry,
                            onChange = { updated ->
                                workingSets = workingSets.toMutableList().apply { this[idx] = updated }
                            }
                        )
                    }
                }

                // 杠铃片配重智能提示
                if (plateHint != null) {
                    Text(
                        text = "杠铃配重参考（第1正式组）：$plateHint",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceElevated)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim().ifEmpty { "自定义动作" }
                    val wRest = (warmupRestText.toIntOrNull() ?: 45).coerceIn(10, 300)
                    val rest = (workingRestText.toIntOrNull() ?: 90).coerceIn(10, 600)
                    val result = ExerciseItem(
                        id = initial?.id ?: UUID.randomUUID().toString(),
                        name = cleanName,
                        muscleGroup = group,
                        warmupSets = warmupSets,
                        workingSets = workingSets,
                        warmupRestSeconds = wRest,
                        restSeconds = rest,
                        completedWarmupSets = (initial?.completedWarmupSets ?: 0).coerceAtMost(warmupSets.size),
                        completedSets = (initial?.completedSets ?: 0).coerceAtMost(workingSets.size)
                    )
                    onConfirm(result)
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

@Composable
private fun SetEntryEditRow(
    tag: String,
    tagColor: Color,
    entry: SetEntry,
    onChange: (SetEntry) -> Unit
) {
    val colors = LocalGymColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceElevated)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(tagColor.copy(alpha = 0.18f))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(tag, color = tagColor, fontSize = 10.5f.sp, fontWeight = FontWeight.Bold)
        }

        // 重量微调 (±2.5kg)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            MiniRoundBtn("-") {
                onChange(entry.copy(weightKg = (entry.weightKg - 2.5f).coerceAtLeast(0f)))
            }
            Text(
                text = if (entry.weightKg <= 0f) "自重" else "${formatWeight(entry.weightKg)}kg",
                color = colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace
            )
            MiniRoundBtn("+") {
                onChange(entry.copy(weightKg = (entry.weightKg + 2.5f).coerceAtMost(500f)))
            }
        }

        // 次数微调 (±1次)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            MiniRoundBtn("-") {
                onChange(entry.copy(reps = (entry.reps - 1).coerceAtLeast(1)))
            }
            Text(
                text = "${entry.reps}次",
                color = colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace
            )
            MiniRoundBtn("+") {
                onChange(entry.copy(reps = (entry.reps + 1).coerceAtMost(200)))
            }
        }
    }
}

@Composable
private fun MiniRoundBtn(symbol: String, onClick: () -> Unit) {
    val colors = LocalGymColors.current
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(colors.surface)
            .border(1.dp, colors.border, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(symbol, color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}
