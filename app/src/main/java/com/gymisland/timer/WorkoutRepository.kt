package com.gymisland.timer

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object WorkoutStore {
    private const val PREFS_NAME = "gym_island_v3_prefs"
    private const val KEY_TODAY_EXERCISES = "today_exercises"
    private const val KEY_TODAY_DATE = "today_date"
    private const val KEY_PLANS = "day_plans_json"
    private const val KEY_LOGS = "workout_logs_json"
    private const val KEY_SETTINGS = "app_settings_json"

    private val _state = MutableStateFlow(WorkoutState())
    val state: StateFlow<WorkoutState> = _state.asStateFlow()

    @Volatile
    private var initialized = false
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val today = todayDateKey()

            val settings = parseSettings(prefs.getString(KEY_SETTINGS, null))
            val plans = parseDayPlans(prefs.getString(KEY_PLANS, null))
            val logs = parseLogs(prefs.getString(KEY_LOGS, null))

            val savedDate = prefs.getString(KEY_TODAY_DATE, null)
            val todayExercises = if (savedDate == today) {
                parseExercises(prefs.getString(KEY_TODAY_EXERCISES, null))
                    ?: plans[today]?.exercises?.takeIf { it.isNotEmpty() }
                    ?: defaultTodayExercises()
            } else {
                plans[today]?.exercises?.takeIf { it.isNotEmpty() }
                    ?: defaultTodayExercises()
            }

            val firstRest = todayExercises.firstOrNull()?.restSeconds ?: 90
            _state.value = WorkoutState(
                todayKey = today,
                exercises = todayExercises,
                currentExerciseIndex = 0,
                currentSet = (todayExercises.firstOrNull()?.completedSets ?: 0).coerceAtLeast(0) + 1,
                phase = TimerPhase.IDLE,
                restDurationSec = firstRest,
                remainingMs = firstRest * 1000L,
                isAppInForeground = _state.value.isAppInForeground,
                settings = settings,
                dayPlans = plans,
                workoutLogs = logs
            )
            initialized = true
        }
    }

    private fun persist() {
        val ctx = appContext ?: return
        val s = _state.value
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_TODAY_DATE, s.todayKey)
            .putString(KEY_TODAY_EXERCISES, serializeExercises(s.exercises))
            .putString(KEY_PLANS, serializeDayPlans(s.dayPlans))
            .putString(KEY_LOGS, serializeLogs(s.workoutLogs))
            .putString(KEY_SETTINGS, serializeSettings(s.settings))
            .apply()
    }

    fun setAppForeground(inForeground: Boolean) {
        _state.update { it.copy(isAppInForeground = inForeground) }
    }

    // === 设置更新 ===
    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        _state.update { it.copy(settings = transform(it.settings)) }
        persist()
    }

    fun saveEdgePosition(dockRight: Boolean, yFraction: Float) {
        _state.update {
            it.copy(
                settings = it.settings.copy(
                    edgeDockRight = dockRight,
                    edgeDockYFraction = yFraction.coerceIn(0.08f, 0.82f)
                )
            )
        }
        persist()
    }

    // === 训练页操作 ===
    fun selectExercise(index: Int) {
        _state.update { s ->
            val target = s.exercises.getOrNull(index) ?: return@update s
            val nextSet = (target.completedSets + 1).coerceIn(1, target.totalSets)
            s.copy(
                currentExerciseIndex = index,
                currentSet = nextSet,
                phase = if (s.phase == TimerPhase.IDLE) TimerPhase.IDLE else TimerPhase.WORKING,
                restDurationSec = target.restSeconds,
                remainingMs = target.restSeconds * 1000L,
                targetEndRealtimeMs = 0L
            )
        }
        persist()
    }

    fun addTodayExercise(name: String, group: MuscleGroup, totalSets: Int, restSeconds: Int) {
        val cleanName = name.trim().ifEmpty { "自定义动作" }
        val newItem = ExerciseItem(
            name = cleanName,
            muscleGroup = group,
            totalSets = totalSets.coerceIn(1, 20),
            restSeconds = restSeconds.coerceIn(10, 600)
        )
        _state.update { s -> s.copy(exercises = s.exercises + newItem) }
        persist()
    }

    fun removeTodayExercise(id: String) {
        _state.update { s ->
            if (s.exercises.size <= 1) return@update s
            val updated = s.exercises.filterNot { it.id == id }
            val newIndex = s.currentExerciseIndex.coerceIn(0, updated.lastIndex)
            val ex = updated[newIndex]
            s.copy(
                exercises = updated,
                currentExerciseIndex = newIndex,
                currentSet = (ex.completedSets + 1).coerceIn(1, ex.totalSets),
                restDurationSec = ex.restSeconds
            )
        }
        persist()
    }

    fun startWorkout() {
        _state.update { s ->
            val ex = s.currentExercise ?: return@update s
            val nextSet = (ex.completedSets + 1).coerceIn(1, ex.totalSets)
            s.copy(
                currentSet = nextSet,
                phase = TimerPhase.WORKING,
                restDurationSec = ex.restSeconds,
                remainingMs = ex.restSeconds * 1000L,
                targetEndRealtimeMs = 0L
            )
        }
    }

    /**
     * 完成当前组 -> 记入当日负荷日志 -> 启动组间歇倒计时
     */
    fun completeCurrentSetAndRest(customSeconds: Int? = null) {
        val now = SystemClock.elapsedRealtime()
        _state.update { s ->
            val ex = s.currentExercise ?: return@update s
            val newCompleted = (ex.completedSets + 1).coerceAtMost(ex.totalSets)
            val updatedExercises = s.exercises.toMutableList().apply {
                this[s.currentExerciseIndex] = ex.copy(completedSets = newCompleted)
            }

            // 同步更新当日负荷记录
            val today = todayDateKey()
            val existingTodayLogs = s.workoutLogs[today].orEmpty().toMutableList()
            val logIdx = existingTodayLogs.indexOfFirst {
                it.exerciseName == ex.name && it.muscleGroup == ex.muscleGroup
            }
            if (logIdx >= 0) {
                existingTodayLogs[logIdx] = existingTodayLogs[logIdx].copy(
                    completedSets = existingTodayLogs[logIdx].completedSets + 1
                )
            } else {
                existingTodayLogs.add(
                    WorkoutLogEntry(
                        dateKey = today,
                        exerciseName = ex.name,
                        muscleGroup = ex.muscleGroup,
                        completedSets = 1
                    )
                )
            }
            val updatedLogs = s.workoutLogs.toMutableMap().apply {
                put(today, existingTodayLogs)
            }

            val sec = (customSeconds ?: ex.restSeconds).coerceIn(5, 600)
            val durationMs = sec * 1000L
            s.copy(
                todayKey = today,
                exercises = updatedExercises,
                workoutLogs = updatedLogs,
                phase = TimerPhase.RESTING,
                restDurationSec = sec,
                remainingMs = durationMs,
                targetEndRealtimeMs = now + durationMs
            )
        }
        persist()
    }

    fun adjustRestSeconds(deltaSec: Int) {
        val now = SystemClock.elapsedRealtime()
        _state.update { s ->
            when (s.phase) {
                TimerPhase.RESTING -> {
                    val newEnd = (s.targetEndRealtimeMs + deltaSec * 1000L).coerceAtLeast(now + 1000L)
                    val newRemaining = (newEnd - now).coerceAtLeast(1000L)
                    val newTotal = maxOf(s.restDurationSec, ((newRemaining + 999L) / 1000L).toInt())
                    s.copy(
                        targetEndRealtimeMs = newEnd,
                        remainingMs = newRemaining,
                        restDurationSec = newTotal
                    )
                }
                TimerPhase.ALERTING -> {
                    val sec = deltaSec.coerceAtLeast(10)
                    val durationMs = sec * 1000L
                    s.copy(
                        phase = TimerPhase.RESTING,
                        restDurationSec = sec,
                        remainingMs = durationMs,
                        targetEndRealtimeMs = now + durationMs
                    )
                }
                else -> s
            }
        }
    }

    fun tickRemaining(): Boolean {
        val s = _state.value
        if (s.phase != TimerPhase.RESTING) return false
        val remaining = (s.targetEndRealtimeMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        return if (remaining <= 0L) {
            _state.update {
                it.copy(
                    phase = TimerPhase.ALERTING,
                    remainingMs = 0L,
                    targetEndRealtimeMs = 0L
                )
            }
            true
        } else {
            _state.update { it.copy(remainingMs = remaining) }
            false
        }
    }

    fun markRestFinishedFromAlarm(): Boolean {
        val s = _state.value
        if (s.phase != TimerPhase.RESTING) return false
        _state.update {
            it.copy(
                phase = TimerPhase.ALERTING,
                remainingMs = 0L,
                targetEndRealtimeMs = 0L
            )
        }
        return true
    }

    fun beginNextSet() {
        _state.update { s ->
            val ex = s.currentExercise ?: return@update s
            if (ex.completedSets < ex.totalSets) {
                s.copy(
                    currentSet = (ex.completedSets + 1).coerceIn(1, ex.totalSets),
                    phase = TimerPhase.WORKING,
                    restDurationSec = ex.restSeconds,
                    remainingMs = ex.restSeconds * 1000L,
                    targetEndRealtimeMs = 0L
                )
            } else {
                // 当前动作已完成，自动跳到下一个未完成动作
                val nextIndex = s.exercises.indexOfFirst { !it.isDone }
                    .takeIf { it >= 0 }
                    ?: ((s.currentExerciseIndex + 1) % s.exercises.size)
                val nextEx = s.exercises[nextIndex]
                s.copy(
                    currentExerciseIndex = nextIndex,
                    currentSet = (nextEx.completedSets + 1).coerceIn(1, nextEx.totalSets),
                    phase = TimerPhase.WORKING,
                    restDurationSec = nextEx.restSeconds,
                    remainingMs = nextEx.restSeconds * 1000L,
                    targetEndRealtimeMs = 0L
                )
            }
        }
        persist()
    }

    fun stopWorkout() {
        _state.update { s ->
            val ex = s.currentExercise
            val rest = ex?.restSeconds ?: 90
            s.copy(
                phase = TimerPhase.IDLE,
                restDurationSec = rest,
                remainingMs = rest * 1000L,
                targetEndRealtimeMs = 0L
            )
        }
        persist()
    }

    // === 计划日历操作 ===
    fun saveDayPlan(dateKey: String, focusGroup: MuscleGroup, exercises: List<ExerciseItem>) {
        val today = todayDateKey()
        _state.update { s ->
            val updatedPlans = s.dayPlans.toMutableMap()
            if (focusGroup == MuscleGroup.REST && exercises.isEmpty()) {
                updatedPlans[dateKey] = DayPlan(dateKey, MuscleGroup.REST, emptyList())
            } else {
                updatedPlans[dateKey] = DayPlan(dateKey, focusGroup, exercises)
            }
            // 如果编辑的是今天且训练未进行中，自动同步到今日训练列表
            val shouldSyncToday = dateKey == today && exercises.isNotEmpty()
            if (shouldSyncToday) {
                val firstRest = exercises.first().restSeconds
                s.copy(
                    dayPlans = updatedPlans,
                    exercises = exercises.map { it.copy(completedSets = 0) },
                    currentExerciseIndex = 0,
                    currentSet = 1,
                    restDurationSec = firstRest,
                    remainingMs = firstRest * 1000L
                )
            } else {
                s.copy(dayPlans = updatedPlans)
            }
        }
        persist()
    }

    fun applyPlanToToday(plan: DayPlan) {
        if (plan.exercises.isEmpty()) return
        _state.update { s ->
            val freshList = plan.exercises.map {
                it.copy(id = UUID.randomUUID().toString(), completedSets = 0)
            }
            val firstRest = freshList.first().restSeconds
            s.copy(
                exercises = freshList,
                currentExerciseIndex = 0,
                currentSet = 1,
                phase = TimerPhase.IDLE,
                restDurationSec = firstRest,
                remainingMs = firstRest * 1000L,
                targetEndRealtimeMs = 0L
            )
        }
        persist()
    }

    fun deleteDayPlan(dateKey: String) {
        _state.update { s ->
            val updated = s.dayPlans.toMutableMap().apply { remove(dateKey) }
            s.copy(dayPlans = updated)
        }
        persist()
    }

    // === JSON 序列化工具 ===
    private fun serializeExercises(list: List<ExerciseItem>): String {
        val arr = JSONArray()
        list.forEach { ex ->
            arr.put(JSONObject().apply {
                put("id", ex.id)
                put("name", ex.name)
                put("muscleGroup", ex.muscleGroup.name)
                put("totalSets", ex.totalSets)
                put("restSeconds", ex.restSeconds)
                put("completedSets", ex.completedSets)
            })
        }
        return arr.toString()
    }

    private fun parseExercises(json: String?): List<ExerciseItem>? {
        if (json.isNullOrBlank()) return null
        return try {
            val arr = JSONArray(json)
            val out = mutableListOf<ExerciseItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                out.add(
                    ExerciseItem(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        name = obj.getString("name"),
                        muscleGroup = MuscleGroup.fromNameOrDefault(obj.optString("muscleGroup")),
                        totalSets = obj.optInt("totalSets", 4).coerceIn(1, 20),
                        restSeconds = obj.optInt("restSeconds", 90).coerceIn(10, 600),
                        completedSets = obj.optInt("completedSets", 0).coerceAtLeast(0)
                    )
                )
            }
            out.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private fun serializeDayPlans(plans: Map<String, DayPlan>): String {
        val root = JSONObject()
        plans.forEach { (dateKey, plan) ->
            root.put(dateKey, JSONObject().apply {
                put("focusGroup", plan.focusGroup.name)
                put("exercises", JSONArray(serializeExercises(plan.exercises)))
            })
        }
        return root.toString()
    }

    private fun parseDayPlans(json: String?): Map<String, DayPlan> {
        if (json.isNullOrBlank()) return emptyMap()
        return try {
            val root = JSONObject(json)
            val map = mutableMapOf<String, DayPlan>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val dateKey = keys.next()
                val obj = root.getJSONObject(dateKey)
                val focus = MuscleGroup.fromNameOrDefault(obj.optString("focusGroup"))
                val exList = parseExercises(obj.optJSONArray("exercises")?.toString()).orEmpty()
                map[dateKey] = DayPlan(dateKey, focus, exList)
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun serializeLogs(logs: Map<String, List<WorkoutLogEntry>>): String {
        val root = JSONObject()
        logs.forEach { (dateKey, entries) ->
            val arr = JSONArray()
            entries.forEach { e ->
                arr.put(JSONObject().apply {
                    put("exerciseName", e.exerciseName)
                    put("muscleGroup", e.muscleGroup.name)
                    put("completedSets", e.completedSets)
                })
            }
            root.put(dateKey, arr)
        }
        return root.toString()
    }

    private fun parseLogs(json: String?): Map<String, List<WorkoutLogEntry>> {
        if (json.isNullOrBlank()) return emptyMap()
        return try {
            val root = JSONObject(json)
            val map = mutableMapOf<String, List<WorkoutLogEntry>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val dateKey = keys.next()
                val arr = root.getJSONArray(dateKey)
                val list = mutableListOf<WorkoutLogEntry>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    list.add(
                        WorkoutLogEntry(
                            dateKey = dateKey,
                            exerciseName = obj.getString("exerciseName"),
                            muscleGroup = MuscleGroup.fromNameOrDefault(obj.optString("muscleGroup")),
                            completedSets = obj.optInt("completedSets", 1).coerceAtLeast(1)
                        )
                    )
                }
                if (list.isNotEmpty()) map[dateKey] = list
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun serializeSettings(s: AppSettings): String {
        return JSONObject().apply {
            put("themeMode", s.themeMode.name)
            put("accentTheme", s.accentTheme.name)
            put("edgeOverlayEnabled", s.edgeOverlayEnabled)
            put("edgeDockRight", s.edgeDockRight)
            put("edgeDockYFraction", s.edgeDockYFraction.toDouble())
            put("soundEnabled", s.soundEnabled)
            put("vibrateEnabled", s.vibrateEnabled)
        }.toString()
    }

    private fun parseSettings(json: String?): AppSettings {
        if (json.isNullOrBlank()) return AppSettings()
        return try {
            val obj = JSONObject(json)
            AppSettings(
                themeMode = ThemeMode.fromNameOrDefault(obj.optString("themeMode")),
                accentTheme = AccentTheme.fromNameOrDefault(obj.optString("accentTheme")),
                edgeOverlayEnabled = obj.optBoolean("edgeOverlayEnabled", true),
                edgeDockRight = obj.optBoolean("edgeDockRight", true),
                edgeDockYFraction = obj.optDouble("edgeDockYFraction", 0.28).toFloat().coerceIn(0.08f, 0.82f),
                soundEnabled = obj.optBoolean("soundEnabled", true),
                vibrateEnabled = obj.optBoolean("vibrateEnabled", true)
            )
        } catch (_: Exception) {
            AppSettings()
        }
    }
}
