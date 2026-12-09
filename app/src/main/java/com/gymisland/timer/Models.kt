package com.gymisland.timer

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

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
    val weeklyMinSets: Int,     // 最低有效周组数 (MEV)
    val weeklyOptMin: Int,      // 最佳增肌周组数下限
    val weeklyOptMax: Int       // 最佳增肌周组数上限 (MAV)
) {
    CHEST("胸部", "胸", 0xFFEF4444, 4, 10, 20),
    BACK("背部", "背", 0xFF3B82F6, 4, 10, 20),
    LEGS("腿部", "腿", 0xFF22C55E, 4, 10, 20),
    SHOULDERS("肩部", "肩", 0xFFF59E0B, 4, 8, 16),
    ARMS("手臂", "臂", 0xFFA855F7, 4, 6, 14),
    CORE("核心", "核", 0xFF06B6D4, 4, 6, 14),
    FULL("全身", "全", 0xFFEC4899, 4, 10, 20),
    REST("休息日", "休", 0xFF64748B, 0, 0, 0);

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
            entries.firstOrNull { it.name == name } ?: LIME
    }
}

data class ExerciseItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val muscleGroup: MuscleGroup = MuscleGroup.CHEST,
    val totalSets: Int = 4,
    val restSeconds: Int = 90,
    val completedSets: Int = 0
) {
    val isDone: Boolean get() = completedSets >= totalSets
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
    val completedSets: Int
)

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentTheme: AccentTheme = AccentTheme.LIME,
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
    val phase: TimerPhase = TimerPhase.IDLE,
    val restDurationSec: Int = 90,
    val remainingMs: Long = 90_000L,
    val targetEndRealtimeMs: Long = 0L,
    val isAppInForeground: Boolean = false,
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

    val overallExerciseProgress: Float
        get() = if (exercises.isEmpty()) 0f else (completedExercisesCount.toFloat() / exercises.size.toFloat()).coerceIn(0f, 1f)

    val overallSetsProgress: Float
        get() = (totalCompletedSets.toFloat() / totalPlannedSets.toFloat()).coerceIn(0f, 1f)

    val allExercisesCompleted: Boolean
        get() = exercises.isNotEmpty() && exercises.all { it.isDone }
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

fun defaultTodayExercises(): List<ExerciseItem> = listOf(
    ExerciseItem(name = "杠铃卧推", muscleGroup = MuscleGroup.CHEST, totalSets = 4, restSeconds = 90),
    ExerciseItem(name = "上斜哑铃卧推", muscleGroup = MuscleGroup.CHEST, totalSets = 4, restSeconds = 90),
    ExerciseItem(name = "蝴蝶机夹胸", muscleGroup = MuscleGroup.CHEST, totalSets = 3, restSeconds = 60),
    ExerciseItem(name = "绳索下压", muscleGroup = MuscleGroup.ARMS, totalSets = 4, restSeconds = 60)
)

fun defaultWorkoutTemplates(): List<WorkoutTemplate> = listOf(
    WorkoutTemplate(
        title = "胸推日",
        focus = MuscleGroup.CHEST,
        exercises = listOf(
            ExerciseItem(name = "杠铃卧推", muscleGroup = MuscleGroup.CHEST, totalSets = 4, restSeconds = 90),
            ExerciseItem(name = "上斜哑铃卧推", muscleGroup = MuscleGroup.CHEST, totalSets = 4, restSeconds = 90),
            ExerciseItem(name = "蝴蝶机夹胸", muscleGroup = MuscleGroup.CHEST, totalSets = 3, restSeconds = 60),
            ExerciseItem(name = "绳索三头下压", muscleGroup = MuscleGroup.ARMS, totalSets = 4, restSeconds = 60)
        )
    ),
    WorkoutTemplate(
        title = "拉背日",
        focus = MuscleGroup.BACK,
        exercises = listOf(
            ExerciseItem(name = "引体向上", muscleGroup = MuscleGroup.BACK, totalSets = 4, restSeconds = 120),
            ExerciseItem(name = "高位下拉", muscleGroup = MuscleGroup.BACK, totalSets = 4, restSeconds = 90),
            ExerciseItem(name = "坐姿划船", muscleGroup = MuscleGroup.BACK, totalSets = 4, restSeconds = 75),
            ExerciseItem(name = "哑铃弯举", muscleGroup = MuscleGroup.ARMS, totalSets = 3, restSeconds = 60)
        )
    ),
    WorkoutTemplate(
        title = "练腿日",
        focus = MuscleGroup.LEGS,
        exercises = listOf(
            ExerciseItem(name = "杠铃深蹲", muscleGroup = MuscleGroup.LEGS, totalSets = 4, restSeconds = 150),
            ExerciseItem(name = "罗马尼亚硬拉", muscleGroup = MuscleGroup.LEGS, totalSets = 4, restSeconds = 120),
            ExerciseItem(name = "腿举", muscleGroup = MuscleGroup.LEGS, totalSets = 4, restSeconds = 90),
            ExerciseItem(name = "坐姿腿屈伸", muscleGroup = MuscleGroup.LEGS, totalSets = 3, restSeconds = 60)
        )
    ),
    WorkoutTemplate(
        title = "肩核心",
        focus = MuscleGroup.SHOULDERS,
        exercises = listOf(
            ExerciseItem(name = "哑铃推举", muscleGroup = MuscleGroup.SHOULDERS, totalSets = 4, restSeconds = 90),
            ExerciseItem(name = "哑铃侧平举", muscleGroup = MuscleGroup.SHOULDERS, totalSets = 4, restSeconds = 45),
            ExerciseItem(name = "绳索面拉", muscleGroup = MuscleGroup.SHOULDERS, totalSets = 4, restSeconds = 60),
            ExerciseItem(name = "悬垂举腿", muscleGroup = MuscleGroup.CORE, totalSets = 4, restSeconds = 60)
        )
    )
)
