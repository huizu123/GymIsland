package com.gymisland.timer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth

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
    // 周一=0 ... 周日=6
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
            // 月份切换栏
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

            // 星期标题行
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

            // 日期网格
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

                            // 优先显示已完成（实心），未完成/未来显示已排计划（褪色）
                            val hasCompleted = logs.isNotEmpty()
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

            // 图例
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

    val cellBg = when {
        isSelected -> colors.surfaceElevated
        else -> Color.Transparent
    }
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
