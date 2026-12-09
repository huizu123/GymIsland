package com.gymisland.timer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 精致 3D 人体正/背面肌群负荷热力图
 * 底图使用高精度 3D 解剖雕塑图（body_front / body_back），叠加柔和肌群热力光斑与点击高亮
 */
@Composable
fun MuscleBodyHeatmap(
    loadStatsByGroup: Map<MuscleGroup, GroupLoadStats>,
    multiplier: Int,
    modifier: Modifier = Modifier
) {
    val colors = LocalGymColors.current
    var focusedGroup by remember { mutableStateOf<MuscleGroup?>(null) }

    // 根据复合负荷分数映射热力颜色与不透明度
    fun heatSpec(group: MuscleGroup): Pair<Color, Float> {
        val stat = loadStatsByGroup[group]
        val score = stat?.compositeScore ?: 0f
        val isFocused = focusedGroup == group
        if (score <= 0.01f && !isFocused) return Color.Transparent to 0f

        val baseColor = when {
            score <= 0.01f -> Color(group.colorHex)
            score < 0.45f -> Color(0xFF38BDF8)   // 轻度激活
            score <= 1.05f -> Color(0xFF22C55E)  // 最佳增肌区间
            else -> Color(0xFFFF5722)            // 高负荷提醒
        }
        val alpha = when {
            isFocused && score <= 0.01f -> 0.48f
            isFocused -> 0.88f
            focusedGroup != null -> 0.22f
            else -> (0.34f + score.coerceAtMost(1.2f) * 0.42f).coerceIn(0.32f, 0.82f)
        }
        return baseColor to alpha
    }

    // 深色模式下稍微柔化白瓷反光，避免刺眼
    val bodyColorFilter = remember(colors.isDark) {
        if (colors.isDark) {
            val m = ColorMatrix(
                floatArrayOf(
                    0.78f, 0f, 0f, 0f, 0f,
                    0f, 0.80f, 0f, 0f, 0f,
                    0f, 0f, 0.86f, 0f, 0f,
                    0f, 0f, 0f, 0.94f, 0f
                )
            )
            ColorFilter.colorMatrix(m)
        } else null
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surfaceElevated.copy(alpha = if (colors.isDark) 0.75f else 0.72f))
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 正面 + 背面 3D 肌肉模型并排
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BodyFigureWithHeat(
                drawableRes = R.drawable.body_front,
                caption = "正面肌群",
                isFront = true,
                colorFilter = bodyColorFilter,
                heatSpec = ::heatSpec,
                modifier = Modifier.weight(1f)
            )
            BodyFigureWithHeat(
                drawableRes = R.drawable.body_back,
                caption = "背面肌群",
                isFront = false,
                colorFilter = bodyColorFilter,
                heatSpec = ::heatSpec,
                modifier = Modifier.weight(1f)
            )
        }

        // 点击切换查看单个肌群高亮详情
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        ) {
            items(MuscleGroup.trainableGroups) { g ->
                val active = focusedGroup == g
                val stat = loadStatsByGroup[g]
                val gc = Color(g.colorHex)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (active) gc else colors.surface)
                        .border(1.dp, if (active) gc else colors.border, RoundedCornerShape(999.dp))
                        .clickable { focusedGroup = if (active) null else g }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (active) Color.White else gc)
                    )
                    Text(
                        text = g.label,
                        color = if (active) Color.White else colors.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    )
                    if ((stat?.workingSets ?: 0) > 0) {
                        Text(
                            text = "${stat!!.workingSets}组",
                            color = if (active) Color.White.copy(alpha = 0.9f) else colors.textSecondary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        // 选中特定肌群时的详细解读条
        focusedGroup?.let { fg ->
            val st = loadStatsByGroup[fg]
            val optMin = fg.weeklyOptMin * multiplier
            val optMax = fg.weeklyOptMax * multiplier
            val tonnageStr = if ((st?.tonnageKg ?: 0f) > 0f) formatTonnage(st!!.tonnageKg) else "自重/未录重"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surface)
                    .border(1.dp, Color(fg.colorHex).copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${fg.label} · ${st?.workingSets ?: 0} 正式组 · $tonnageStr",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "建议 $optMin–$optMax 组",
                    color = Color(fg.colorHex),
                    fontSize = 11.5f.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        // 热力图例
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HeatLegendDot(Color(0xFF94A3B8), "未练")
            HeatLegendDot(Color(0xFF38BDF8), "偏低")
            HeatLegendDot(Color(0xFF22C55E), "最佳负荷")
            HeatLegendDot(Color(0xFFFF5722), "高负荷")
        }
    }
}

@Composable
private fun BodyFigureWithHeat(
    drawableRes: Int,
    caption: String,
    isFront: Boolean,
    colorFilter: ColorFilter?,
    heatSpec: (MuscleGroup) -> Pair<Color, Float>,
    modifier: Modifier = Modifier
) {
    val colors = LocalGymColors.current

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 严格匹配 body_front / body_back 334:682 比例，确保热力坐标精准贴合
        Box(
            modifier = Modifier
                .height(228.dp)
                .aspectRatio(334f / 682f),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = drawableRes),
                contentDescription = caption,
                contentScale = ContentScale.Fit,
                colorFilter = colorFilter,
                modifier = Modifier.fillMaxSize()
            )

            // 叠加柔和肌群热力光斑（精准对齐 3D 人体解剖比例）
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                fun drawMuscleGlow(nx: Float, ny: Float, radiusFrac: Float, group: MuscleGroup) {
                    val (c, a) = heatSpec(group)
                    if (a <= 0.01f) return
                    val center = Offset(w * nx, h * ny)
                    val r = w * radiusFrac
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                c.copy(alpha = a),
                                c.copy(alpha = a * 0.45f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = r
                        ),
                        radius = r,
                        center = center,
                        blendMode = BlendMode.SrcOver
                    )
                }

                if (isFront) {
                    // 肩部（三角肌左右）
                    drawMuscleGlow(0.25f, 0.24f, 0.13f, MuscleGroup.SHOULDERS)
                    drawMuscleGlow(0.75f, 0.24f, 0.13f, MuscleGroup.SHOULDERS)
                    // 胸部（胸大肌左右）
                    drawMuscleGlow(0.41f, 0.27f, 0.15f, MuscleGroup.CHEST)
                    drawMuscleGlow(0.59f, 0.27f, 0.15f, MuscleGroup.CHEST)
                    // 核心（腹直肌）
                    drawMuscleGlow(0.50f, 0.37f, 0.14f, MuscleGroup.CORE)
                    drawMuscleGlow(0.50f, 0.44f, 0.12f, MuscleGroup.CORE)
                    // 手臂（肱二头肌与前臂）
                    drawMuscleGlow(0.21f, 0.34f, 0.11f, MuscleGroup.ARMS)
                    drawMuscleGlow(0.79f, 0.34f, 0.11f, MuscleGroup.ARMS)
                    // 腿部（股四头肌左右）
                    drawMuscleGlow(0.41f, 0.61f, 0.16f, MuscleGroup.LEGS)
                    drawMuscleGlow(0.59f, 0.61f, 0.16f, MuscleGroup.LEGS)
                } else {
                    // 肩部（三角肌后束）
                    drawMuscleGlow(0.27f, 0.24f, 0.12f, MuscleGroup.SHOULDERS)
                    drawMuscleGlow(0.73f, 0.24f, 0.12f, MuscleGroup.SHOULDERS)
                    // 背部（斜方肌 + 背阔肌左右）
                    drawMuscleGlow(0.50f, 0.23f, 0.14f, MuscleGroup.BACK)
                    drawMuscleGlow(0.41f, 0.31f, 0.16f, MuscleGroup.BACK)
                    drawMuscleGlow(0.59f, 0.31f, 0.16f, MuscleGroup.BACK)
                    drawMuscleGlow(0.50f, 0.40f, 0.13f, MuscleGroup.BACK)
                    // 手臂（肱三头肌左右）
                    drawMuscleGlow(0.24f, 0.34f, 0.10f, MuscleGroup.ARMS)
                    drawMuscleGlow(0.76f, 0.34f, 0.10f, MuscleGroup.ARMS)
                    // 腿部（臀大肌 + 腘绳肌 + 小腿）
                    drawMuscleGlow(0.43f, 0.51f, 0.14f, MuscleGroup.LEGS)
                    drawMuscleGlow(0.57f, 0.51f, 0.14f, MuscleGroup.LEGS)
                    drawMuscleGlow(0.42f, 0.65f, 0.14f, MuscleGroup.LEGS)
                    drawMuscleGlow(0.58f, 0.65f, 0.14f, MuscleGroup.LEGS)
                    drawMuscleGlow(0.42f, 0.80f, 0.11f, MuscleGroup.LEGS)
                    drawMuscleGlow(0.58f, 0.80f, 0.11f, MuscleGroup.LEGS)
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        Text(
            text = caption,
            color = colors.textSecondary,
            fontSize = 11.5f.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun HeatLegendDot(color: Color, label: String) {
    val colors = LocalGymColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(label, color = colors.textSecondary, fontSize = 10.5f.sp)
    }
}
