package com.gymisland.timer

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

enum class TimerPhase {
    IDLE,      // 未开始训练
    WORKING,   // 正在做这一组
    RESTING,   // 组间歇倒计时中
    ALERTING,  // 休息结束提醒中
    COMPLETED  // 今日全部动作已完成
}

enum class MuscleGroup(
    val label: String,
    val shortLabel: String,
    val colorHex: Long,
    val weeklyMinSets: Int,        // 最低有效周组数 (MEV)
    val weeklyOptMin: Int,         // 最佳增肌周组数下限
    val weeklyOptMax: Int,         // 最佳增肌周组数上限 (MAV)
    val weeklyRefTonnageKg: Int    // 参考周容量吨位基准 (kg)，用于综合负荷热力计算
) {
    CHEST("胸部", "胸", 0xFFEF4444, 4, 10, 20, 4800),
    BACK("背部", "背", 0xFF3B82F6, 4, 10, 20, 5200),
    LEGS("腿部", "腿", 0xFF22C55E, 4, 10, 20, 7200),
    SHOULDERS("肩部", "肩", 0xFFF59E0B, 4, 8, 16, 2400),
    ARMS("手臂", "臂", 0xFFA855F7, 4, 6, 14, 1800),
    CORE("核心", "核", 0xFF06B6D4, 4, 6, 14, 1200),
    FULL("全身", "全", 0xFFEC4899, 4, 10, 20, 6000),
    REST("休息日", "休", 0xFF64748B, 0, 0, 0, 0);

    companion object {
        fun fromNameOrDefault(name: String?): MuscleGroup {
            return entries.firstOrNull { it.name == name } ?: CHEST
        }

        val trainableGroups: List<MuscleGroup>
            get() = listOf(CHEST, BACK, LEGS, SHOULDERS, ARMS, CORE)
    }
}

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    DARK("深色"),
    LIGHT("浅色");

    companion object {
        fun fromNameOrDefault(name: String?): ThemeMode =
            entries.firstOrNull { it.name == name } ?: DARK
    }
}

enum class AccentTheme(
    val label: String,
    val primaryHex: Long,
    val darkOnPrimaryHex: Long
) {
    LIME("荧光绿", 0xFFB8FF3C, 0xFF0A0C10),
    BLUE("电光蓝", 0xFF38BDF8, 0xFF07131C),
    ORANGE("熔岩橙", 0xFFFF7849, 0xFF1A0B05),
    VIOLET("极光紫", 0xFFA78BFA, 0xFF120B24),
    CRIMSON("绯红", 0xFFFB7185, 0xFF1F080D);

    companion object {
        fun fromNameOrDefault(name: String?): AccentTheme =
            entries.firstOrNull { it.name == name } ?: BLUE
    }
}

/**
 * 单组重量与次数（支持热身组和正式组独立配置）
 */
data class SetEntry(
    val weightKg: Float = 20f,
    val reps: Int = 10
) {
    val volumeLoadKg: Float
        get() = (weightKg.coerceAtLeast(0f) * reps.coerceAtLeast(0))

    /** Epley (1985) 公式估算 1RM */
    val estimated1RM: Float
        get() = if (weightKg > 0f && reps > 0) {
            if (reps == 1) weightKg else weightKg * (1f + reps / 30f)
        } else 0f

    fun shortSummary(): String {
        val w = if (weightKg <= 0f) "自重" else "${formatWeight(weightKg)}kg"
        return "$w×$reps"
    }
}

data class ExerciseItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val muscleGroup: MuscleGroup = MuscleGroup.CHEST,
    val warmupSets: List<SetEntry> = emptyList(),
    val workingSets: List<SetEntry> = List(4) { SetEntry(20f, 10) },
    val warmupRestSeconds: Int = 45,
    val restSeconds: Int = 90,
    val completedWarmupSets: Int = 0,
    val completedSets: Int = 0
) {
    val totalWarmupSets: Int get() = warmupSets.size
    val totalSets: Int get() = workingSets.size.coerceAtLeast(1)
    val totalAllSets: Int get() = totalWarmupSets + totalSets
    val completedAllSets: Int
        get() = completedWarmupSets.coerceAtMost(totalWarmupSets) + completedSets.coerceAtMost(totalSets)

    val isCurrentlyWarmup: Boolean
        get() = completedWarmupSets < totalWarmupSets

    val isDone: Boolean
        get() = completedSets >= totalSets

    val currentStageSetIndex: Int
        get() = if (isCurrentlyWarmup) {
            completedWarmupSets.coerceIn(0, (totalWarmupSets - 1).coerceAtLeast(0))
        } else {
            completedSets.coerceIn(0, (totalSets - 1).coerceAtLeast(0))
        }

    val currentActiveSetEntry: SetEntry
        get() = if (isCurrentlyWarmup) {
            warmupSets.getOrNull(currentStageSetIndex) ?: SetEntry(10f, 12)
        } else {
            workingSets.getOrNull(currentStageSetIndex) ?: SetEntry(20f, 10)
        }

    val currentActiveRestSeconds: Int
        get() = if (isCurrentlyWarmup) warmupRestSeconds else restSeconds

    val plannedWorkingVolumeKg: Float
        get() = workingSets.sumOf { it.volumeLoadKg.toDouble() }.toFloat()
}

data class WorkoutTemplate(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val focus: MuscleGroup,
    val exercises: List<ExerciseItem>
)

data class DayPlan(
    val dateKey: String,
    val focusGroup: MuscleGroup = MuscleGroup.CHEST,
    val exercises: List<ExerciseItem> = emptyList()
)

data class WorkoutLogEntry(
    val dateKey: String,
    val exerciseName: String,
    val muscleGroup: MuscleGroup,
    val completedSets: Int,
    val setRecords: List<SetEntry> = emptyList(),
    val warmupRecords: List<SetEntry> = emptyList()
) {
    /** 正式组总容量负荷 (Volume Load = Σ weight × reps) */
    val volumeLoadKg: Float
        get() = if (setRecords.isNotEmpty()) {
            setRecords.sumOf { it.volumeLoadKg.toDouble() }.toFloat()
        } else 0f

    val totalReps: Int
        get() = if (setRecords.isNotEmpty()) {
            setRecords.sumOf { it.reps }
        } else completedSets * 10

    val bestEstimated1RM: Float
        get() = setRecords.maxOfOrNull { it.estimated1RM } ?: 0f

    val avgWeightKg: Float
        get() {
            val weighted = setRecords.filter { it.weightKg > 0f }
            return if (weighted.isNotEmpty()) {
                weighted.map { it.weightKg }.average().toFloat()
            } else 0f
        }
}

/** 部位复合负荷统计（结合有效组数 + 吨位容量 + 总次数） */
data class GroupLoadStats(
    val group: MuscleGroup,
    val workingSets: Int,
    val totalReps: Int,
    val tonnageKg: Float,
    val compositeScore: Float // 0f ~ 1.5f，1.0f 约等于最佳区间上限
)

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val accentTheme: AccentTheme = AccentTheme.BLUE,
    val edgeOverlayEnabled: Boolean = true,
    val edgeDockRight: Boolean = true,
    val edgeDockYFraction: Float = 0.28f,
    val soundEnabled: Boolean = true,
    val vibrateEnabled: Boolean = true
)

data class WorkoutState(
    val todayKey: String = todayDateKey(),
    val exercises: List<ExerciseItem> = defaultTodayExercises(),
    val currentExerciseIndex: Int = 0,
    val currentSet: Int = 1,
    val isCurrentSetWarmup: Boolean = false,
    val phase: TimerPhase = TimerPhase.IDLE,
    val restDurationSec: Int = 90,
    val remainingMs: Long = 90_000L,
    val targetEndRealtimeMs: Long = 0L,
    val isAppInForeground: Boolean = false,
    val lastPrBanner: String? = null,
    val settings: AppSettings = AppSettings(),
    val dayPlans: Map<String, DayPlan> = emptyMap(),
    val workoutLogs: Map<String, List<WorkoutLogEntry>> = emptyMap(),
    val templates: List<WorkoutTemplate> = defaultWorkoutTemplates()
) {
    val currentExercise: ExerciseItem?
        get() = exercises.getOrNull(currentExerciseIndex)

    val restProgressFraction: Float
        get() {
            if (phase != TimerPhase.RESTING || restDurationSec <= 0) return 0f
            val totalMs = restDurationSec * 1000L
            return ((totalMs - remainingMs).toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
        }

    val completedExercisesCount: Int
        get() = exercises.count { it.isDone }

    val totalPlannedSets: Int
        get() = exercises.sumOf { it.totalSets }.coerceAtLeast(1)

    val totalCompletedSets: Int
        get() = exercises.sumOf { it.completedSets.coerceAtMost(it.totalSets) }

    val todayCompletedTonnageKg: Float
        get() = workoutLogs[todayKey].orEmpty().sumOf { it.volumeLoadKg.toDouble() }.toFloat()

    val overallExerciseProgress: Float
        get() = if (exercises.isEmpty()) 0f else (completedExercisesCount.toFloat() / exercises.size.toFloat()).coerceIn(0f, 1f)

    val overallSetsProgress: Float
        get() = (totalCompletedSets.toFloat() / totalPlannedSets.toFloat()).coerceIn(0f, 1f)

    val allExercisesCompleted: Boolean
        get() = exercises.isNotEmpty() && exercises.all { it.isDone }

    /** 查找上个训练日该动作的正式组记录（严格早于今天） */
    fun previousSessionFor(exerciseName: String): WorkoutLogEntry? {
        val target = exerciseName.trim()
        if (target.isEmpty()) return null
        return workoutLogs.entries
            .filter { it.key < todayKey }
            .sortedByDescending { it.key }
            .firstNotNullOfOrNull { (_, list) ->
                list.firstOrNull { it.exerciseName.equals(target, ignoreCase = true) && it.completedSets > 0 }
            }
    }

    /** 查找历史最高估算 1RM（严格早于今天） */
    fun bestHistorical1RM(exerciseName: String): Float {
        val target = exerciseName.trim()
        if (target.isEmpty()) return 0f
        return workoutLogs.entries
            .filter { it.key < todayKey }
            .flatMap { it.value }
            .filter { it.exerciseName.equals(target, ignoreCase = true) }
            .maxOfOrNull { it.bestEstimated1RM } ?: 0f
    }

    /** 连续训练周数 Streak（参考 Duolingo / Apple Fitness） */
    fun weeklyStreakCount(): Int {
        val today = LocalDate.now()
        var weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        var streak = 0
        for (w in 0 until 52) {
            val weekEnd = weekStart.plusDays(6)
            val hasLog = workoutLogs.any { (k, entries) ->
                val d = parseDateKey(k)
                !d.isBefore(weekStart) && !d.isAfter(weekEnd) && entries.any { it.completedSets > 0 }
            }
            if (hasLog) {
                streak++
                weekStart = weekStart.minusWeeks(1)
            } else {
                // 本周如果还没练，允许从上周开始算连续
                if (w == 0) {
                    weekStart = weekStart.minusWeeks(1)
                    continue
                }
                break
            }
        }
        return streak
    }

    /** 本周已打卡天数 */
    fun thisWeekTrainedDays(): Int {
        val today = LocalDate.now()
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return workoutLogs.count { (k, entries) ->
            val d = parseDateKey(k)
            !d.isBefore(weekStart) && !d.isAfter(today) && entries.any { it.completedSets > 0 }
        }
    }
}

private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

fun todayDateKey(): String = LocalDate.now().format(DATE_FMT)

fun LocalDate.toDateKey(): String = this.format(DATE_FMT)

fun parseDateKey(key: String): LocalDate = try {
    LocalDate.parse(key, DATE_FMT)
} catch (_: Exception) {
    LocalDate.now()
}

fun formatCountdown(ms: Long): String {
    val totalSeconds = ((ms + 999L) / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%02d:%02d".format(minutes, seconds)
}

fun formatWeight(kg: Float): String {
    if (kg <= 0f) return "0"
    val rounded = (kg * 10f).roundToInt() / 10f
    return if (abs(rounded - rounded.toInt()) < 0.05f) {
        rounded.toInt().toString()
    } else {
        "%.1f".format(rounded)
    }
}

fun formatTonnage(kg: Float): String {
    return when {
        kg <= 0f -> "0 kg"
        kg >= 10000f -> "%.2f t".format(kg / 1000f)
        kg >= 1000f -> "%.1f k".format(kg / 1000f)
        else -> "${kg.roundToInt()} kg"
    }
}

/** 杠铃片快速配重建议（标准 20kg 奥杆，参考 Strong / JEFIT） */
fun suggestBarbellPlates(totalKg: Float, barKg: Float = 20f): String? {
    if (totalKg < barKg + 2.5f) return null
    var perSide = (totalKg - barKg) / 2f
    val plates = listOf(20f, 15f, 10f, 5f, 2.5f, 1.25f)
    val chosen = mutableListOf<String>()
    for (p in plates) {
        while (perSide >= p - 0.01f && chosen.size < 6) {
            chosen.add(formatWeight(p))
            perSide -= p
        }
    }
    if (chosen.isEmpty()) return null
    return "20kg杆 + 每侧 ${chosen.joinToString("+")} kg"
}

/** 计算区间内各肌群复合负荷（结合有效组数 + 吨位容量） */
fun computeGroupLoadStats(
    logs: Map<String, List<WorkoutLogEntry>>,
    startDate: LocalDate,
    endDate: LocalDate,
    multiplier: Int
): Map<MuscleGroup, GroupLoadStats> {
    val setsMap = MuscleGroup.trainableGroups.associateWith { 0 }.toMutableMap()
    val repsMap = MuscleGroup.trainableGroups.associateWith { 0 }.toMutableMap()
    val tonnageMap = MuscleGroup.trainableGroups.associateWith { 0f }.toMutableMap()

    logs.forEach { (dateKey, entries) ->
        val d = parseDateKey(dateKey)
        if (!d.isBefore(startDate) && !d.isAfter(endDate)) {
            entries.forEach { entry ->
                if (setsMap.containsKey(entry.muscleGroup)) {
                    setsMap[entry.muscleGroup] = (setsMap[entry.muscleGroup] ?: 0) + entry.completedSets
                    repsMap[entry.muscleGroup] = (repsMap[entry.muscleGroup] ?: 0) + entry.totalReps
                    tonnageMap[entry.muscleGroup] = (tonnageMap[entry.muscleGroup] ?: 0f) + entry.volumeLoadKg
                }
            }
        }
    }

    return MuscleGroup.trainableGroups.associateWith { g ->
        val sets = setsMap[g] ?: 0
        val reps = repsMap[g] ?: 0
        val tonnage = tonnageMap[g] ?: 0f
        val setRatio = sets.toFloat() / (g.weeklyOptMax * multiplier).coerceAtLeast(1).toFloat()
        val tonnageRatio = if (g.weeklyRefTonnageKg > 0) {
            tonnage / (g.weeklyRefTonnageKg * multiplier).toFloat()
        } else 0f
        // 既有重量记录时：60% 有效组数 + 40% 吨位容量；无重量（如自重）时按组数计算
        val composite = if (tonnage > 0f) {
            (setRatio * 0.60f + tonnageRatio * 0.40f).coerceIn(0f, 1.5f)
        } else {
            setRatio.coerceIn(0f, 1.5f)
        }
        GroupLoadStats(
            group = g,
            workingSets = sets,
            totalReps = reps,
            tonnageKg = tonnage,
            compositeScore = composite
        )
    }
}

fun defaultTodayExercises(): List<ExerciseItem> = listOf(
    ExerciseItem(
        name = "杠铃卧推",
        muscleGroup = MuscleGroup.CHEST,
        warmupSets = listOf(SetEntry(20f, 12), SetEntry(40f, 8)),
        workingSets = listOf(SetEntry(60f, 10), SetEntry(65f, 8), SetEntry(65f, 8), SetEntry(60f, 10)),
        warmupRestSeconds = 45,
        restSeconds = 120
    ),
    ExerciseItem(
        name = "上斜哑铃卧推",
        muscleGroup = MuscleGroup.CHEST,
        warmupSets = listOf(SetEntry(15f, 12)),
        workingSets = List(4) { SetEntry(22.5f, 10) },
        warmupRestSeconds = 45,
        restSeconds = 90
    ),
    ExerciseItem(
        name = "蝴蝶机夹胸",
        muscleGroup = MuscleGroup.CHEST,
        warmupSets = emptyList(),
        workingSets = List(3) { SetEntry(35f, 12) },
        warmupRestSeconds = 30,
        restSeconds = 60
    ),
    ExerciseItem(
        name = "绳索下压",
        muscleGroup = MuscleGroup.ARMS,
        warmupSets = emptyList(),
        workingSets = List(4) { SetEntry(25f, 12) },
        warmupRestSeconds = 30,
        restSeconds = 60
    )
)

fun defaultWorkoutTemplates(): List<WorkoutTemplate> = listOf(
    WorkoutTemplate(
        title = "胸推日",
        focus = MuscleGroup.CHEST,
        exercises = defaultTodayExercises()
    ),
    WorkoutTemplate(
        title = "拉背日",
        focus = MuscleGroup.BACK,
        exercises = listOf(
            ExerciseItem(
                name = "引体向上",
                muscleGroup = MuscleGroup.BACK,
                warmupSets = listOf(SetEntry(0f, 6)),
                workingSets = List(4) { SetEntry(0f, 10) },
                warmupRestSeconds = 45,
                restSeconds = 120
            ),
            ExerciseItem(
                name = "高位下拉",
                muscleGroup = MuscleGroup.BACK,
                warmupSets = listOf(SetEntry(30f, 12)),
                workingSets = List(4) { SetEntry(50f, 10) },
                warmupRestSeconds = 45,
                restSeconds = 90
            ),
            ExerciseItem(
                name = "坐姿划船",
                muscleGroup = MuscleGroup.BACK,
                warmupSets = emptyList(),
                workingSets = List(4) { SetEntry(45f, 12) },
                warmupRestSeconds = 40,
                restSeconds = 75
            ),
            ExerciseItem(
                name = "哑铃弯举",
                muscleGroup = MuscleGroup.ARMS,
                warmupSets = emptyList(),
                workingSets = List(3) { SetEntry(12.5f, 12) },
                warmupRestSeconds = 30,
                restSeconds = 60
            )
        )
    ),
    WorkoutTemplate(
        title = "练腿日",
        focus = MuscleGroup.LEGS,
        exercises = listOf(
            ExerciseItem(
                name = "杠铃深蹲",
                muscleGroup = MuscleGroup.LEGS,
                warmupSets = listOf(SetEntry(20f, 12), SetEntry(50f, 8)),
                workingSets = listOf(SetEntry(80f, 8), SetEntry(85f, 8), SetEntry(85f, 6), SetEntry(80f, 8)),
                warmupRestSeconds = 60,
                restSeconds = 150
            ),
            ExerciseItem(
                name = "罗马尼亚硬拉",
                muscleGroup = MuscleGroup.LEGS,
                warmupSets = listOf(SetEntry(40f, 10)),
                workingSets = List(4) { SetEntry(70f, 10) },
                warmupRestSeconds = 50,
                restSeconds = 120
            ),
            ExerciseItem(
                name = "腿举",
                muscleGroup = MuscleGroup.LEGS,
                warmupSets = emptyList(),
                workingSets = List(4) { SetEntry(120f, 12) },
                warmupRestSeconds = 45,
                restSeconds = 90
            ),
            ExerciseItem(
                name = "坐姿腿屈伸",
                muscleGroup = MuscleGroup.LEGS,
                warmupSets = emptyList(),
                workingSets = List(3) { SetEntry(45f, 15) },
                warmupRestSeconds = 30,
                restSeconds = 60
            )
        )
    ),
    WorkoutTemplate(
        title = "肩核心",
        focus = MuscleGroup.SHOULDERS,
        exercises = listOf(
            ExerciseItem(
                name = "哑铃推举",
                muscleGroup = MuscleGroup.SHOULDERS,
                warmupSets = listOf(SetEntry(10f, 12)),
                workingSets = List(4) { SetEntry(17.5f, 10) },
                warmupRestSeconds = 45,
                restSeconds = 90
            ),
            ExerciseItem(
                name = "哑铃侧平举",
                muscleGroup = MuscleGroup.SHOULDERS,
                warmupSets = emptyList(),
                workingSets = List(4) { SetEntry(7.5f, 15) },
                warmupRestSeconds = 30,
                restSeconds = 45
            ),
            ExerciseItem(
                name = "绳索面拉",
                muscleGroup = MuscleGroup.SHOULDERS,
                warmupSets = emptyList(),
                workingSets = List(4) { SetEntry(20f, 15) },
                warmupRestSeconds = 30,
                restSeconds = 60
            ),
            ExerciseItem(
                name = "悬垂举腿",
                muscleGroup = MuscleGroup.CORE,
                warmupSets = emptyList(),
                workingSets = List(4) { SetEntry(0f, 15) },
                warmupRestSeconds = 30,
                restSeconds = 60
            )
        )
    )
)
