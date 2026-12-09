package com.gymisland.timer

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth

/**
 * 优雅月度甘特/时间轴进度视图（每天向后推进，月底走完本月）
 * 顶部：本月推进主进度条 + 打卡统计
 * 下方：按周分段甘特轨道（周一~周日），已训练日亮起彩色胶囊块，未来计划日呈半透明预览态
 */
@Composable
fun WorkoutGanttTimelineCard(
    yearMonth: YearMonth,
    selectedDate: LocalDate,
    workoutLogs: Map<String, List<WorkoutLogEntry>>,
    dayPlans: Map<String, DayPlan>,
    onMonthChange: (YearMonth) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalGymColors.current
    val today = LocalDate.now()
    val daysInMonth = yearMonth.lengthOfMonth()
    val firstDay = yearMonth.atDay(1)
    val leadingEmpty = firstDay.dayOfWeek.value - 1
    val totalWeeks = ((leadingEmpty + daysInMonth + 6) / 7)

    // 计算本月时间推进进度
    val currentMonthYm = YearMonth.from(today)
    val elapsedDays = when {
        yearMonth.isBefore(currentMonthYm) -> daysInMonth
        yearMonth.isAfter(currentMonthYm) -> 0
        else -> today.dayOfMonth
    }
    val monthProgressTarget = (elapsedDays.toFloat() / daysInMonth.toFloat()).coerceIn(0f, 1f)
    val animatedMonthProgress by animateFloatAsState(
        targetValue = monthProgressTarget,
        animationSpec = tween(450),
        label = "monthTimeline"
    )

    // 统计本月训练天数与总吨位
    var trainedDays = 0
    var monthTonnage = 0f
    for (d in 1..daysInMonth) {
        val key = yearMonth.atDay(d).toDateKey()
        val entries = workoutLogs[key].orEmpty()
        if (entries.any { it.completedSets > 0 }) {
            trainedDays++
            monthTonnage += entries.sumOf { it.volumeLoadKg.toDouble() }.toFloat()
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = RoundedCornerShape(22.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, colors.border, RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // 顶部月份切换 + 本月统计
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onMonthChange(yearMonth.minusMonths(1)) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "上个月",
                        tint = colors.textPrimary
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${yearMonth.year}年${yearMonth.monthValue}月 · 推进轴",
                        color = colors.textPrimary,
                        fontSize = 15.5f.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "已推进 $elapsedDays/$daysInMonth 天 · 打卡 $trainedDays 天" +
                            if (monthTonnage > 0f) " · ${formatTonnage(monthTonnage)}" else "",
                        color = colors.textSecondary,
                        fontSize = 11.sp
                    )
                }
                IconButton(
                    onClick = { onMonthChange(yearMonth.plusMonths(1)) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "下个月",
                        tint = colors.textPrimary
                    )
                }
            }

            // 本月推进总进度条（从月初平滑走到月底）
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.trackBg)
                ) {
                    if (animatedMonthProgress > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedMonthProgress)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(colors.workingBlue, colors.accent)
                                    )
                                )
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("1日", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    Text(
                        text = "${(monthProgressTarget * 100).toInt()}%",
                        color = colors.accent,
                        fontSize = 10.5f.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text("${daysInMonth}日", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }

            // 星期列头（对齐下方甘特轨道）
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.width(34.dp))
                listOf("一", "二", "三", "四", "五", "六", "日").forEach { w ->
                    Text(
                        text = w,
                        color = colors.textSecondary,
                        fontSize = 10.5f.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 按周分段的甘特时间流轨道（W1 ~ W5/W6）
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                for (weekIdx in 0 until totalWeeks) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "W${weekIdx + 1}",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.width(34.dp)
                        )

                        // 整周连续圆角甘特轨道底槽
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(colors.surfaceElevated.copy(alpha = 0.72f))
                                .padding(horizontal = 3.dp, vertical = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            for (col in 0 until 7) {
                                val dayNum = weekIdx * 7 + col - leadingEmpty + 1
                                if (dayNum < 1 || dayNum > daysInMonth) {
                                    Spacer(Modifier.weight(1f))
                                } else {
                                    val date = yearMonth.atDay(dayNum)
                                    val key = date.toDateKey()
                                    val logs = workoutLogs[key].orEmpty()
                                    val plan = dayPlans[key]
                                    val isToday = date == today
                                    val isSelected = date == selectedDate
                                    val isPastOrToday = !date.isAfter(today)
                                    val hasCompleted = logs.any { it.completedSets > 0 } && isPastOrToday

                                    val dominantGroup = if (hasCompleted) {
                                        logs.groupBy { it.muscleGroup }
                                            .maxByOrNull { (_, list) -> list.sumOf { it.completedSets } }
                                            ?.key
                                    } else plan?.focusGroup

                                    val gColor = dominantGroup?.let { Color(it.colorHex) }
                                    val cellBg = when {
                                        hasCompleted && gColor != null -> gColor
                                        !hasCompleted && plan != null && gColor != null -> gColor.copy(alpha = 0.22f)
                                        isPastOrToday -> colors.trackBg.copy(alpha = 0.75f)
                                        else -> Color.Transparent
                                    }
                                    val borderColor = when {
                                        isSelected -> colors.textPrimary
                                        isToday -> colors.accent
                                        !hasCompleted && plan != null && gColor != null -> gColor.copy(alpha = 0.5f)
                                        else -> Color.Transparent
                                    }

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(cellBg)
                                            .border(
                                                width = if (isSelected) 1.6.dp else if (isToday) 1.2.dp else if (!hasCompleted && plan != null) 0.8.dp else 0.dp,
                                                color = borderColor,
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .clickable { onSelectDate(date) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = dayNum.toString(),
                                                color = when {
                                                    hasCompleted -> Color.White
                                                    isToday -> colors.accent
                                                    isPastOrToday -> colors.textPrimary
                                                    else -> colors.textSecondary.copy(alpha = 0.65f)
                                                },
                                                fontSize = 10.sp,
                                                fontWeight = if (hasCompleted || isToday || isSelected) FontWeight.Bold else FontWeight.Normal,
                                                lineHeight = 11.sp
                                            )
                                            if (hasCompleted && dominantGroup != null) {
                                                Text(
                                                    text = dominantGroup.shortLabel,
                                                    color = Color.White.copy(alpha = 0.92f),
                                                    fontSize = 8.5f.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    lineHeight = 9.sp
                                                )
                                            } else if (!hasCompleted && plan != null && dominantGroup != null) {
                                                Text(
                                                    text = dominantGroup.shortLabel,
                                                    color = (gColor ?: colors.textSecondary).copy(alpha = 0.85f),
                                                    fontSize = 8.5f.sp,
                                                    lineHeight = 9.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 简洁图例
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GanttLegendItem(colors.trackBg, "已走日期")
                GanttLegendItem(colors.accent, "完成训练(实)")
                GanttLegendItem(colors.accent.copy(alpha = 0.25f), "未来计划(淡)")
            }
        }
    }
}

@Composable
private fun GanttLegendItem(color: Color, label: String) {
    val colors = LocalGymColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color)
        )
        Text(label, color = colors.textSecondary, fontSize = 10.sp)
    }
}

@Composable
fun WorkoutMonthCalendar(
    yearMonth: YearMonth,
    selectedDate: LocalDate,
    workoutLogs: Map<String, List<WorkoutLogEntry>>,
    dayPlans: Map<String, DayPlan>,
    onMonthChange: (YearMonth) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalGymColors.current
    val today = LocalDate.now()
    val firstDayOfMonth = yearMonth.atDay(1)
    val daysInMonth = yearMonth.lengthOfMonth()
    val leadingEmpty = firstDayOfMonth.dayOfWeek.value - 1
    val totalCells = ((leadingEmpty + daysInMonth + 6) / 7) * 7

    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = RoundedCornerShape(22.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, colors.border, RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { onMonthChange(yearMonth.minusMonths(1)) }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "上个月",
                        tint = colors.textPrimary
                    )
                }
                Text(
                    text = "${yearMonth.year}年${yearMonth.monthValue}月",
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(onClick = { onMonthChange(yearMonth.plusMonths(1)) }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "下个月",
                        tint = colors.textPrimary
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            val weekLabels = listOf("一", "二", "三", "四", "五", "六", "日")
            Row(modifier = Modifier.fillMaxWidth()) {
                weekLabels.forEach { label ->
                    Text(
                        text = label,
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            val rows = totalCells / 7
            for (r in 0 until rows) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (c in 0 until 7) {
                        val cellIndex = r * 7 + c
                        val dayNum = cellIndex - leadingEmpty + 1
                        if (dayNum < 1 || dayNum > daysInMonth) {
                            Spacer(modifier = Modifier.weight(1f).aspectRatio(0.86f))
                        } else {
                            val date = yearMonth.atDay(dayNum)
                            val key = date.toDateKey()
                            val logs = workoutLogs[key].orEmpty()
                            val plan = dayPlans[key]
                            val isToday = date == today
                            val isSelected = date == selectedDate
                            val isFuture = date.isAfter(today)

                            val hasCompleted = logs.any { it.completedSets > 0 }
                            val dominantLogGroup = if (hasCompleted) {
                                logs.groupBy { it.muscleGroup }
                                    .maxByOrNull { (_, entries) -> entries.sumOf { it.completedSets } }
                                    ?.key
                            } else null
                            val totalSetsDone = logs.sumOf { it.completedSets }

                            val badgeGroup = dominantLogGroup ?: plan?.focusGroup
                            val isSolid = hasCompleted && !isFuture
                            val isFadedPlan = !isSolid && plan != null

                            CalendarDayCell(
                                dayNum = dayNum,
                                isToday = isToday,
                                isSelected = isSelected,
                                badgeGroup = badgeGroup,
                                isSolid = isSolid,
                                isFadedPlan = isFadedPlan,
                                setsCount = totalSetsDone,
                                onClick = { onSelectDate(date) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(colors.accent)
                    )
                    Text("已完成(实)", color = colors.textSecondary, fontSize = 10.5f.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(colors.accent.copy(alpha = 0.28f))
                            .border(0.75.dp, colors.accent.copy(alpha = 0.55f), RoundedCornerShape(2.dp))
                    )
                    Text("已排计划(褪色)", color = colors.textSecondary, fontSize = 10.5f.sp)
                }
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    dayNum: Int,
    isToday: Boolean,
    isSelected: Boolean,
    badgeGroup: MuscleGroup?,
    isSolid: Boolean,
    isFadedPlan: Boolean,
    setsCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalGymColors.current
    val groupColor = badgeGroup?.let { Color(it.colorHex) }

    val cellBg = if (isSelected) colors.surfaceElevated else Color.Transparent
    val cellBorder = when {
        isSelected -> colors.accent
        isToday -> colors.accent.copy(alpha = 0.45f)
        else -> Color.Transparent
    }

    Column(
        modifier = modifier
            .aspectRatio(0.84f)
            .clip(RoundedCornerShape(12.dp))
            .background(cellBg)
            .border(
                width = if (isSelected) 1.5.dp else if (isToday) 1.dp else 0.dp,
                color = cellBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable { onClick() }
            .padding(vertical = 3.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = dayNum.toString(),
            color = if (isToday) colors.accent else colors.textPrimary,
            fontSize = 12.sp,
            fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal
        )

        if (badgeGroup != null && groupColor != null && (isSolid || isFadedPlan)) {
            val pillBg = if (isSolid) groupColor else groupColor.copy(alpha = 0.22f)
            val pillText = if (isSolid) Color.White else groupColor.copy(alpha = 0.78f)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(pillBg)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isSolid && setsCount > 0) "${badgeGroup.shortLabel}$setsCount" else badgeGroup.shortLabel,
                    color = pillText,
                    fontSize = 9.5f.sp,
                    fontWeight = if (isSolid) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        } else {
            Spacer(Modifier.height(14.dp))
        }
    }
}
