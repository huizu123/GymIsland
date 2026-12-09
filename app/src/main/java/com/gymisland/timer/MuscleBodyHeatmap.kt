package com.gymisland.timer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 简洁现代的人体肌群负荷示意图（正面 + 背面），根据各部位完成组数与推荐容量动态着色
 */
@Composable
fun MuscleBodyHeatmap(
    volumeByGroup: Map<MuscleGroup, Int>,
    multiplier: Int, // 1=周, 4=月
    modifier: Modifier = Modifier
) {
    val colors = LocalGymColors.current

    fun colorFor(group: MuscleGroup): Color {
        val sets = volumeByGroup[group] ?: 0
        if (sets <= 0) return colors.trackBg
        val optMin = (group.weeklyOptMin * multiplier).coerceAtLeast(1)
        val optMax = (group.weeklyOptMax * multiplier).coerceAtLeast(optMin + 1)
        val base = Color(group.colorHex)
        return when {
            sets < optMin -> base.copy(alpha = 0.42f)
            sets <= optMax -> base.copy(alpha = 0.88f)
            else -> Color(0xFFFF5722) // 超出推荐上限，高亮预警
        }
    }

    val neutralBody = if (colors.isDark) Color(0xFF2B3344) else Color(0xFFCBD5E1)
    val chestColor = colorFor(MuscleGroup.CHEST)
    val backColor = colorFor(MuscleGroup.BACK)
    val legColor = colorFor(MuscleGroup.LEGS)
    val shoulderColor = colorFor(MuscleGroup.SHOULDERS)
    val armColor = colorFor(MuscleGroup.ARMS)
    val coreColor = colorFor(MuscleGroup.CORE)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // === 正面视图（胸 / 肩 / 手臂 / 核心 / 腿前侧） ===
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(modifier = Modifier.size(width = 112.dp, height = 166.dp)) {
                    val w = size.width
                    val h = size.height
                    val cx = w / 2f

                    // 头部 & 颈部
                    drawCircle(color = neutralBody, radius = w * 0.11f, center = Offset(cx, h * 0.09f))
                    drawRoundRect(
                        color = neutralBody,
                        topLeft = Offset(cx - w * 0.045f, h * 0.15f),
                        size = Size(w * 0.09f, h * 0.05f),
                        cornerRadius = CornerRadius(4f, 4f)
                    )

                    // 双肩（三角肌）
                    drawRoundRect(
                        color = shoulderColor,
                        topLeft = Offset(cx - w * 0.30f, h * 0.19f),
                        size = Size(w * 0.13f, h * 0.10f),
                        cornerRadius = CornerRadius(14f, 14f)
                    )
                    drawRoundRect(
                        color = shoulderColor,
                        topLeft = Offset(cx + w * 0.17f, h * 0.19f),
                        size = Size(w * 0.13f, h * 0.10f),
                        cornerRadius = CornerRadius(14f, 14f)
                    )

                    // 胸部（左右胸大肌）
                    drawRoundRect(
                        color = chestColor,
                        topLeft = Offset(cx - w * 0.16f, h * 0.20f),
                        size = Size(w * 0.15f, h * 0.13f),
                        cornerRadius = CornerRadius(10f, 10f)
                    )
                    drawRoundRect(
                        color = chestColor,
                        topLeft = Offset(cx + w * 0.01f, h * 0.20f),
                        size = Size(w * 0.15f, h * 0.13f),
                        cornerRadius = CornerRadius(10f, 10f)
                    )

                    // 核心（腹直肌）
                    drawRoundRect(
                        color = coreColor,
                        topLeft = Offset(cx - w * 0.13f, h * 0.35f),
                        size = Size(w * 0.26f, h * 0.18f),
                        cornerRadius = CornerRadius(10f, 10f)
                    )

                    // 双臂（二头/前臂）
                    drawRoundRect(
                        color = armColor,
                        topLeft = Offset(cx - w * 0.32f, h * 0.30f),
                        size = Size(w * 0.10f, h * 0.24f),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                    drawRoundRect(
                        color = armColor,
                        topLeft = Offset(cx + w * 0.22f, h * 0.30f),
                        size = Size(w * 0.10f, h * 0.24f),
                        cornerRadius = CornerRadius(12f, 12f)
                    )

                    // 双腿（股四头肌 + 小腿）
                    drawRoundRect(
                        color = legColor,
                        topLeft = Offset(cx - w * 0.17f, h * 0.56f),
                        size = Size(w * 0.145f, h * 0.39f),
                        cornerRadius = CornerRadius(14f, 14f)
                    )
                    drawRoundRect(
                        color = legColor,
                        topLeft = Offset(cx + w * 0.025f, h * 0.56f),
                        size = Size(w * 0.145f, h * 0.39f),
                        cornerRadius = CornerRadius(14f, 14f)
                    )
                }
                Text("正面（胸 / 肩 / 臂 / 核 / 腿）", color = colors.textSecondary, fontSize = 10.5f.sp)
            }

            // === 背面视图（背 / 肩后束 / 手臂后侧 / 臀腿后侧） ===
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(modifier = Modifier.size(width = 112.dp, height = 166.dp)) {
                    val w = size.width
                    val h = size.height
                    val cx = w / 2f

                    // 头部 & 颈部
                    drawCircle(color = neutralBody, radius = w * 0.11f, center = Offset(cx, h * 0.09f))
                    drawRoundRect(
                        color = neutralBody,
                        topLeft = Offset(cx - w * 0.045f, h * 0.15f),
                        size = Size(w * 0.09f, h * 0.05f),
                        cornerRadius = CornerRadius(4f, 4f)
                    )

                    // 双肩后束
                    drawRoundRect(
                        color = shoulderColor,
                        topLeft = Offset(cx - w * 0.30f, h * 0.19f),
                        size = Size(w * 0.13f, h * 0.10f),
                        cornerRadius = CornerRadius(14f, 14f)
                    )
                    drawRoundRect(
                        color = shoulderColor,
                        topLeft = Offset(cx + w * 0.17f, h * 0.19f),
                        size = Size(w * 0.13f, h * 0.10f),
                        cornerRadius = CornerRadius(14f, 14f)
                    )

                    // 上背与背阔肌（大块倒梯形视觉）
                    drawRoundRect(
                        color = backColor,
                        topLeft = Offset(cx - w * 0.16f, h * 0.20f),
                        size = Size(w * 0.32f, h * 0.19f),
                        cornerRadius = CornerRadius(14f, 14f)
                    )
                    // 下背/竖脊肌
                    drawRoundRect(
                        color = backColor.copy(alpha = (backColor.alpha * 0.85f).coerceAtLeast(0.15f)),
                        topLeft = Offset(cx - w * 0.12f, h * 0.40f),
                        size = Size(w * 0.24f, h * 0.13f),
                        cornerRadius = CornerRadius(10f, 10f)
                    )

                    // 双臂（肱三头肌）
                    drawRoundRect(
                        color = armColor,
                        topLeft = Offset(cx - w * 0.32f, h * 0.30f),
                        size = Size(w * 0.10f, h * 0.24f),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                    drawRoundRect(
                        color = armColor,
                        topLeft = Offset(cx + w * 0.22f, h * 0.30f),
                        size = Size(w * 0.10f, h * 0.24f),
                        cornerRadius = CornerRadius(12f, 12f)
                    )

                    // 臀腿后链（臀大肌 + 腘绳肌）
                    drawRoundRect(
                        color = legColor,
                        topLeft = Offset(cx - w * 0.17f, h * 0.56f),
                        size = Size(w * 0.145f, h * 0.39f),
                        cornerRadius = CornerRadius(14f, 14f)
                    )
                    drawRoundRect(
                        color = legColor,
                        topLeft = Offset(cx + w * 0.025f, h * 0.56f),
                        size = Size(w * 0.145f, h * 0.39f),
                        cornerRadius = CornerRadius(14f, 14f)
                    )
                }
                Text("背面（背 / 肩 / 臂 / 腿）", color = colors.textSecondary, fontSize = 10.5f.sp)
            }
        }

        Spacer(Modifier.height(10.dp))

        // 负荷强度图例
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(colors.trackBg, "未练")
            LegendDot(colors.accent.copy(alpha = 0.42f), "偏低")
            LegendDot(colors.accent, "最佳区间")
            LegendDot(Color(0xFFFF5722), "超量预警")
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    val colors = LocalGymColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(label, color = colors.textSecondary, fontSize = 10.5f.sp, fontWeight = FontWeight.Medium)
    }
}
