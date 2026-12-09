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
    private const val KEY_TEMPLATES = "custom_templates_json"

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
            val templates = parseTemplates(prefs.getString(KEY_TEMPLATES, null)) ?: defaultWorkoutTemplates()

            val savedDate = prefs.getString(KEY_TODAY_DATE, null)
            val todayExercises = if (savedDate == today) {
                parseExercises(prefs.getString(KEY_TODAY_EXERCISES, null))
                    ?: plans[today]?.exercises?.takeIf { it.isNotEmpty() }
                    ?: defaultTodayExercises()
            } else {
                plans[today]?.exercises?.takeIf { it.isNotEmpty() }
                    ?: defaultTodayExercises()
            }

            val allDone = todayExercises.isNotEmpty() && todayExercises.all { it.isDone }
            val firstUndoneIdx = todayExercises.indexOfFirst { !it.isDone }.coerceAtLeast(0)
            val firstEx = todayExercises.getOrNull(firstUndoneIdx)
            val isWarmup = firstEx?.isCurrentlyWarmup ?: false
            val nextSetNum = if (isWarmup) {
                (firstEx?.completedWarmupSets ?: 0) + 1
            } else {
                ((firstEx?.completedSets ?: 0) + 1).coerceIn(1, firstEx?.totalSets ?: 4)
            }
            val initRest = firstEx?.currentActiveRestSeconds ?: 90

            _state.value = WorkoutState(
                todayKey = today,
                exercises = todayExercises,
                currentExerciseIndex = firstUndoneIdx,
                currentSet = nextSetNum,
                isCurrentSetWarmup = isWarmup,
                phase = if (allDone) TimerPhase.COMPLETED else TimerPhase.IDLE,
                restDurationSec = initRest,
                remainingMs = initRest * 1000L,
                isAppInForeground = _state.value.isAppInForeground,
                settings = settings,
                dayPlans = plans,
                workoutLogs = logs,
                templates = templates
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
            .putString(KEY_TEMPLATES, serializeTemplates(s.templates))
            .apply()
    }

    fun setAppForeground(inForeground: Boolean) {
        _state.update { it.copy(isAppInForeground = inForeground) }
    }

    fun dismissPrBanner() {
        _state.update { it.copy(lastPrBanner = null) }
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
            val isWarmup = target.isCurrentlyWarmup
            val nextSet = if (isWarmup) {
                (target.completedWarmupSets + 1).coerceIn(1, target.totalWarmupSets)
            } else {
                (target.completedSets + 1).coerceIn(1, target.totalSets)
            }
            val newPhase = when {
                s.phase == TimerPhase.COMPLETED -> TimerPhase.IDLE
                s.phase == TimerPhase.IDLE -> TimerPhase.IDLE
                else -> TimerPhase.WORKING
            }
            val activeRest = target.currentActiveRestSeconds
            s.copy(
                currentExerciseIndex = index,
                currentSet = nextSet,
                isCurrentSetWarmup = isWarmup,
                phase = newPhase,
                restDurationSec = activeRest,
                remainingMs = activeRest * 1000L,
                targetEndRealtimeMs = 0L
            )
        }
        persist()
    }

    fun addTodayExercise(item: ExerciseItem) {
        _state.update { s ->
            val updated = s.exercises + item
            val wasCompleted = s.phase == TimerPhase.COMPLETED
            s.copy(
                exercises = updated,
                currentExerciseIndex = if (wasCompleted) updated.lastIndex else s.currentExerciseIndex,
                currentSet = if (wasCompleted) 1 else s.currentSet,
                isCurrentSetWarmup = if (wasCompleted) item.isCurrentlyWarmup else s.isCurrentSetWarmup,
                phase = if (wasCompleted) TimerPhase.IDLE else s.phase,
                restDurationSec = if (wasCompleted) item.currentActiveRestSeconds else s.restDurationSec,
                remainingMs = if (wasCompleted) item.currentActiveRestSeconds * 1000L else s.remainingMs
            )
        }
        persist()
    }

    fun updateTodayExercise(updatedItem: ExerciseItem) {
        _state.update { s ->
            val idx = s.exercises.indexOfFirst { it.id == updatedItem.id }
            if (idx < 0) return@update s
            val list = s.exercises.toMutableList().apply { this[idx] = updatedItem }
            if (idx == s.currentExerciseIndex) {
                val isWarmup = updatedItem.isCurrentlyWarmup
                val nextSet = if (isWarmup) {
                    (updatedItem.completedWarmupSets + 1).coerceIn(1, updatedItem.totalWarmupSets)
                } else {
                    (updatedItem.completedSets + 1).coerceIn(1, updatedItem.totalSets)
                }
                val restSec = updatedItem.currentActiveRestSeconds
                s.copy(
                    exercises = list,
                    currentSet = nextSet,
                    isCurrentSetWarmup = isWarmup,
                    restDurationSec = if (s.phase == TimerPhase.RESTING) s.restDurationSec else restSec,
                    remainingMs = if (s.phase == TimerPhase.RESTING) s.remainingMs else restSec * 1000L
                )
            } else {
                s.copy(exercises = list)
            }
        }
        persist()
    }

    /** 在训练主卡片中实时调整当前组的重量与次数 */
    fun updateCurrentSetWeightReps(weightKg: Float, reps: Int) {
        val cleanW = weightKg.coerceIn(0f, 500f)
        val cleanR = reps.coerceIn(1, 200)
        _state.update { s ->
            val ex = s.currentExercise ?: return@update s
            val updatedEx = if (ex.isCurrentlyWarmup) {
                val idx = ex.currentStageSetIndex
                val list = ex.warmupSets.toMutableList()
                if (idx in list.indices) list[idx] = SetEntry(cleanW, cleanR)
                ex.copy(warmupSets = list)
            } else {
                val idx = ex.currentStageSetIndex
                val list = ex.workingSets.toMutableList()
                if (idx in list.indices) list[idx] = SetEntry(cleanW, cleanR)
                ex.copy(workingSets = list)
            }
            val exercises = s.exercises.toMutableList().apply { this[s.currentExerciseIndex] = updatedEx }
            s.copy(exercises = exercises)
        }
        persist()
    }

    /** 一键套用上个训练日的正式组重量与次数 */
    fun applyPreviousSessionToCurrent() {
        _state.update { s ->
            val ex = s.currentExercise ?: return@update s
            val prev = s.previousSessionFor(ex.name) ?: return@update s
            if (prev.setRecords.isEmpty()) return@update s
            val updatedWorking = ex.workingSets.mapIndexed { i, old ->
                prev.setRecords.getOrNull(i) ?: prev.setRecords.lastOrNull() ?: old
            }
            val updatedEx = ex.copy(workingSets = updatedWorking)
            val list = s.exercises.toMutableList().apply { this[s.currentExerciseIndex] = updatedEx }
            s.copy(exercises = list)
        }
        persist()
    }

    fun removeTodayExercise(id: String) {
        _state.update { s ->
            if (s.exercises.size <= 1) return@update s
            val updated = s.exercises.filterNot { it.id == id }
            val newIndex = s.currentExerciseIndex.coerceIn(0, updated.lastIndex)
            val ex = updated[newIndex]
            val allDone = updated.all { it.isDone }
            val isWarmup = ex.isCurrentlyWarmup
            val nextSet = if (isWarmup) {
                (ex.completedWarmupSets + 1).coerceIn(1, ex.totalWarmupSets)
            } else {
                (ex.completedSets + 1).coerceIn(1, ex.totalSets)
            }
            s.copy(
                exercises = updated,
                currentExerciseIndex = newIndex,
                currentSet = nextSet,
                isCurrentSetWarmup = isWarmup,
                restDurationSec = ex.currentActiveRestSeconds,
                phase = if (allDone) TimerPhase.COMPLETED else s.phase
            )
        }
        persist()
    }

    fun resetTodayWorkout() {
        _state.update { s ->
            val resetList = s.exercises.map { it.copy(completedWarmupSets = 0, completedSets = 0) }
            val first = resetList.firstOrNull()
            val firstRest = first?.currentActiveRestSeconds ?: 90
            s.copy(
                exercises = resetList,
                currentExerciseIndex = 0,
                currentSet = 1,
                isCurrentSetWarmup = first?.isCurrentlyWarmup ?: false,
                phase = TimerPhase.IDLE,
                restDurationSec = firstRest,
                remainingMs = firstRest * 1000L,
                targetEndRealtimeMs = 0L,
                lastPrBanner = null
            )
        }
        persist()
    }

    fun startWorkout() {
        _state.update { s ->
            val targetIdx = if (s.currentExercise?.isDone == true) {
                s.exercises.indexOfFirst { !it.isDone }
            } else {
                s.currentExerciseIndex
            }
            if (targetIdx < 0) {
                return@update s.copy(phase = TimerPhase.COMPLETED, targetEndRealtimeMs = 0L)
            }
            val ex = s.exercises[targetIdx]
            val isWarmup = ex.isCurrentlyWarmup
            val nextSet = if (isWarmup) {
                (ex.completedWarmupSets + 1).coerceIn(1, ex.totalWarmupSets)
            } else {
                (ex.completedSets + 1).coerceIn(1, ex.totalSets)
            }
            val restSec = ex.currentActiveRestSeconds
            s.copy(
                currentExerciseIndex = targetIdx,
                currentSet = nextSet,
                isCurrentSetWarmup = isWarmup,
                phase = TimerPhase.WORKING,
                restDurationSec = restSec,
                remainingMs = restSec * 1000L,
                targetEndRealtimeMs = 0L
            )
        }
    }

    /**
     * 完成当前组（热身组或正式组）-> 记入日志 -> 触发热身/正式对应倒计时；全部完成则进入 COMPLETED
     */
    fun completeCurrentSetAndRest(customSeconds: Int? = null): Boolean {
        val now = SystemClock.elapsedRealtime()
        var finishedAll = false
        _state.update { s ->
            val ex = s.currentExercise ?: return@update s
            val today = todayDateKey()
            val existingTodayLogs = s.workoutLogs[today].orEmpty().toMutableList()
            val logIdx = existingTodayLogs.indexOfFirst {
                it.exerciseName == ex.name && it.muscleGroup == ex.muscleGroup
            }

            if (ex.isCurrentlyWarmup) {
                // 完成一组热身 -> 使用热身专属休息时长，不计入正式有效组数
                val performedSet = ex.currentActiveSetEntry
                val newWarmupDone = (ex.completedWarmupSets + 1).coerceAtMost(ex.totalWarmupSets)
                val updatedEx = ex.copy(completedWarmupSets = newWarmupDone)
                val updatedExercises = s.exercises.toMutableList().apply {
                    this[s.currentExerciseIndex] = updatedEx
                }

                if (logIdx >= 0) {
                    val old = existingTodayLogs[logIdx]
                    existingTodayLogs[logIdx] = old.copy(warmupRecords = old.warmupRecords + performedSet)
                } else {
                    existingTodayLogs.add(
                        WorkoutLogEntry(
                            dateKey = today,
                            exerciseName = ex.name,
                            muscleGroup = ex.muscleGroup,
                            completedSets = 0,
                            setRecords = emptyList(),
                            warmupRecords = listOf(performedSet)
                        )
                    )
                }
                val updatedLogs = s.workoutLogs.toMutableMap().apply { put(today, existingTodayLogs) }
                val sec = (customSeconds ?: ex.warmupRestSeconds).coerceIn(5, 600)
                val durationMs = sec * 1000L
                s.copy(
                    todayKey = today,
                    exercises = updatedExercises,
                    workoutLogs = updatedLogs,
                    isCurrentSetWarmup = true,
                    phase = TimerPhase.RESTING,
                    restDurationSec = sec,
                    remainingMs = durationMs,
                    targetEndRealtimeMs = now + durationMs
                )
            } else {
                // 完成一组正式组 -> 记录实际重量与次数 + 检测 PR
                val performedSet = ex.currentActiveSetEntry
                val newCompleted = (ex.completedSets + 1).coerceAtMost(ex.totalSets)
                val updatedEx = ex.copy(completedSets = newCompleted)
                val updatedExercises = s.exercises.toMutableList().apply {
                    this[s.currentExerciseIndex] = updatedEx
                }

                val prevBest1RM = s.bestHistorical1RM(ex.name)
                val this1RM = performedSet.estimated1RM
                val prBanner = if (prevBest1RM > 0f && this1RM > prevBest1RM + 0.5f) {
                    "新纪录！${ex.name} 估算1RM ${formatWeight(this1RM)}kg（+${formatWeight(this1RM - prevBest1RM)}kg）"
                } else {
                    s.lastPrBanner
                }

                if (logIdx >= 0) {
                    val old = existingTodayLogs[logIdx]
                    existingTodayLogs[logIdx] = old.copy(
                        completedSets = old.completedSets + 1,
                        setRecords = old.setRecords + performedSet
                    )
                } else {
                    existingTodayLogs.add(
                        WorkoutLogEntry(
                            dateKey = today,
                            exerciseName = ex.name,
                            muscleGroup = ex.muscleGroup,
                            completedSets = 1,
                            setRecords = listOf(performedSet)
                        )
                    )
                }
                val updatedLogs = s.workoutLogs.toMutableMap().apply { put(today, existingTodayLogs) }

                val allDoneNow = updatedExercises.all { it.isDone }
                if (allDoneNow) {
                    finishedAll = true
                    s.copy(
                        todayKey = today,
                        exercises = updatedExercises,
                        workoutLogs = updatedLogs,
                        isCurrentSetWarmup = false,
                        lastPrBanner = prBanner,
                        phase = TimerPhase.COMPLETED,
                        remainingMs = 0L,
                        targetEndRealtimeMs = 0L
                    )
                } else {
                    val sec = (customSeconds ?: ex.restSeconds).coerceIn(5, 600)
                    val durationMs = sec * 1000L
                    s.copy(
                        todayKey = today,
                        exercises = updatedExercises,
                        workoutLogs = updatedLogs,
                        isCurrentSetWarmup = false,
                        lastPrBanner = prBanner,
                        phase = TimerPhase.RESTING,
                        restDurationSec = sec,
                        remainingMs = durationMs,
                        targetEndRealtimeMs = now + durationMs
                    )
                }
            }
        }
        persist()
        return finishedAll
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

    /**
     * 进入下一组（热身 -> 热身/正式 -> 下一个动作 -> COMPLETED）
     */
    fun beginNextSet(): Boolean {
        var isCompleted = false
        _state.update { s ->
            val ex = s.currentExercise ?: return@update s
            if (!ex.isDone) {
                val isWarmup = ex.isCurrentlyWarmup
                val nextSet = if (isWarmup) {
                    (ex.completedWarmupSets + 1).coerceIn(1, ex.totalWarmupSets)
                } else {
                    (ex.completedSets + 1).coerceIn(1, ex.totalSets)
                }
                val restSec = ex.currentActiveRestSeconds
                s.copy(
                    currentSet = nextSet,
                    isCurrentSetWarmup = isWarmup,
                    phase = TimerPhase.WORKING,
                    restDurationSec = restSec,
                    remainingMs = restSec * 1000L,
                    targetEndRealtimeMs = 0L
                )
            } else {
                val nextIndex = s.exercises.indexOfFirst { !it.isDone }
                if (nextIndex < 0) {
                    isCompleted = true
                    s.copy(
                        phase = TimerPhase.COMPLETED,
                        isCurrentSetWarmup = false,
                        remainingMs = 0L,
                        targetEndRealtimeMs = 0L
                    )
                } else {
                    val nextEx = s.exercises[nextIndex]
                    val isWarmup = nextEx.isCurrentlyWarmup
                    val nextSet = if (isWarmup) {
                        (nextEx.completedWarmupSets + 1).coerceIn(1, nextEx.totalWarmupSets)
                    } else {
                        (nextEx.completedSets + 1).coerceIn(1, nextEx.totalSets)
                    }
                    val restSec = nextEx.currentActiveRestSeconds
                    s.copy(
                        currentExerciseIndex = nextIndex,
                        currentSet = nextSet,
                        isCurrentSetWarmup = isWarmup,
                        phase = TimerPhase.WORKING,
                        restDurationSec = restSec,
                        remainingMs = restSec * 1000L,
                        targetEndRealtimeMs = 0L
                    )
                }
            }
        }
        persist()
        return isCompleted
    }

    fun stopWorkout() {
        _state.update { s ->
            val ex = s.currentExercise
            val rest = ex?.currentActiveRestSeconds ?: 90
            val allDone = s.exercises.isNotEmpty() && s.exercises.all { it.isDone }
            s.copy(
                phase = if (allDone) TimerPhase.COMPLETED else TimerPhase.IDLE,
                restDurationSec = rest,
                remainingMs = rest * 1000L,
                targetEndRealtimeMs = 0L
            )
        }
        persist()
    }

    // === 负荷日志编辑（修正组数/重量/次数、删除、补录） ===
    fun updateLogEntrySets(dateKey: String, index: Int, newSets: Int) {
        _state.update { s ->
            val list = s.workoutLogs[dateKey].orEmpty().toMutableList()
            if (index !in list.indices) return@update s
            if (newSets <= 0) {
                list.removeAt(index)
            } else {
                val old = list[index]
                val clamped = newSets.coerceIn(1, 50)
                val adjustedRecords = when {
                    old.setRecords.isEmpty() -> emptyList()
                    clamped > old.setRecords.size -> old.setRecords + List(clamped - old.setRecords.size) { old.setRecords.last() }
                    else -> old.setRecords.take(clamped)
                }
                list[index] = old.copy(completedSets = clamped, setRecords = adjustedRecords)
            }
            val updatedLogs = s.workoutLogs.toMutableMap().apply {
                if (list.isEmpty()) remove(dateKey) else put(dateKey, list)
            }
            s.copy(workoutLogs = updatedLogs)
        }
        persist()
    }

    fun updateLogEntry(dateKey: String, index: Int, updated: WorkoutLogEntry) {
        _state.update { s ->
            val list = s.workoutLogs[dateKey].orEmpty().toMutableList()
            if (index !in list.indices) return@update s
            list[index] = updated
            val updatedLogs = s.workoutLogs.toMutableMap().apply { put(dateKey, list) }
            s.copy(workoutLogs = updatedLogs)
        }
        persist()
    }

    fun deleteLogEntry(dateKey: String, index: Int) {
        updateLogEntrySets(dateKey, index, 0)
    }

    fun addManualLogEntry(
        dateKey: String,
        exerciseName: String,
        group: MuscleGroup,
        sets: Int,
        weightKg: Float = 20f,
        reps: Int = 10
    ) {
        val cleanName = exerciseName.trim().ifEmpty { "补充训练" }
        val cleanSets = sets.coerceIn(1, 50)
        val cleanWeight = weightKg.coerceIn(0f, 500f)
        val cleanReps = reps.coerceIn(1, 200)
        val addedRecords = List(cleanSets) { SetEntry(cleanWeight, cleanReps) }

        _state.update { s ->
            val list = s.workoutLogs[dateKey].orEmpty().toMutableList()
            val existingIdx = list.indexOfFirst { it.exerciseName == cleanName && it.muscleGroup == group }
            if (existingIdx >= 0) {
                val old = list[existingIdx]
                list[existingIdx] = old.copy(
                    completedSets = (old.completedSets + cleanSets).coerceAtMost(50),
                    setRecords = old.setRecords + addedRecords
                )
            } else {
                list.add(
                    WorkoutLogEntry(
                        dateKey = dateKey,
                        exerciseName = cleanName,
                        muscleGroup = group,
                        completedSets = cleanSets,
                        setRecords = addedRecords
                    )
                )
            }
            val updatedLogs = s.workoutLogs.toMutableMap().apply { put(dateKey, list) }
            s.copy(workoutLogs = updatedLogs)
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
            val shouldSyncToday = dateKey == today && exercises.isNotEmpty()
            if (shouldSyncToday) {
                val fresh = exercises.map { it.copy(completedWarmupSets = 0, completedSets = 0) }
                val first = fresh.first()
                val firstRest = first.currentActiveRestSeconds
                s.copy(
                    dayPlans = updatedPlans,
                    exercises = fresh,
                    currentExerciseIndex = 0,
                    currentSet = 1,
                    isCurrentSetWarmup = first.isCurrentlyWarmup,
                    phase = TimerPhase.IDLE,
                    restDurationSec = firstRest,
                    remainingMs = firstRest * 1000L,
                    targetEndRealtimeMs = 0L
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
                it.copy(id = UUID.randomUUID().toString(), completedWarmupSets = 0, completedSets = 0)
            }
            val first = freshList.first()
            val firstRest = first.currentActiveRestSeconds
            s.copy(
                exercises = freshList,
                currentExerciseIndex = 0,
                currentSet = 1,
                isCurrentSetWarmup = first.isCurrentlyWarmup,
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

    // === 自定义快捷模板管理 ===
    fun saveTemplate(template: WorkoutTemplate) {
        _state.update { s ->
            val list = s.templates.toMutableList()
            val idx = list.indexOfFirst { it.id == template.id }
            if (idx >= 0) {
                list[idx] = template
            } else {
                list.add(template)
            }
            s.copy(templates = list)
        }
        persist()
    }

    fun deleteTemplate(templateId: String) {
        _state.update { s ->
            s.copy(templates = s.templates.filterNot { it.id == templateId })
        }
        persist()
    }

    // === JSON 序列化工具（完全向下兼容旧版数据） ===
    private fun serializeSetEntries(list: List<SetEntry>): JSONArray {
        val arr = JSONArray()
        list.forEach { entry ->
            arr.put(JSONObject().apply {
                put("w", entry.weightKg.toDouble())
                put("r", entry.reps)
            })
        }
        return arr
    }

    private fun parseSetEntries(arr: JSONArray?): List<SetEntry> {
        if (arr == null) return emptyList()
        val out = mutableListOf<SetEntry>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            out.add(
                SetEntry(
                    weightKg = obj.optDouble("w", 20.0).toFloat().coerceIn(0f, 500f),
                    reps = obj.optInt("r", 10).coerceIn(1, 200)
                )
            )
        }
        return out
    }

    private fun serializeExercises(list: List<ExerciseItem>): String {
        val arr = JSONArray()
        list.forEach { ex ->
            arr.put(JSONObject().apply {
                put("id", ex.id)
                put("name", ex.name)
                put("muscleGroup", ex.muscleGroup.name)
                put("totalSets", ex.totalSets)
                put("warmupSets", serializeSetEntries(ex.warmupSets))
                put("workingSets", serializeSetEntries(ex.workingSets))
                put("warmupRestSeconds", ex.warmupRestSeconds)
                put("restSeconds", ex.restSeconds)
                put("completedWarmupSets", ex.completedWarmupSets)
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
                val legacyTotalSets = obj.optInt("totalSets", 4).coerceIn(1, 20)
                val parsedWorking = parseSetEntries(obj.optJSONArray("workingSets"))
                val workingSets = if (parsedWorking.isNotEmpty()) {
                    parsedWorking
                } else {
                    List(legacyTotalSets) { SetEntry(20f, 10) }
                }
                val warmupSets = parseSetEntries(obj.optJSONArray("warmupSets"))
                out.add(
                    ExerciseItem(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        name = obj.getString("name"),
                        muscleGroup = MuscleGroup.fromNameOrDefault(obj.optString("muscleGroup")),
                        warmupSets = warmupSets,
                        workingSets = workingSets,
                        warmupRestSeconds = obj.optInt("warmupRestSeconds", 45).coerceIn(10, 300),
                        restSeconds = obj.optInt("restSeconds", 90).coerceIn(10, 600),
                        completedWarmupSets = obj.optInt("completedWarmupSets", 0).coerceAtLeast(0),
                        completedSets = obj.optInt("completedSets", 0).coerceAtLeast(0)
                    )
                )
            }
            out.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private fun serializeTemplates(list: List<WorkoutTemplate>): String {
        val arr = JSONArray()
        list.forEach { t ->
            arr.put(JSONObject().apply {
                put("id", t.id)
                put("title", t.title)
                put("focus", t.focus.name)
                put("exercises", JSONArray(serializeExercises(t.exercises)))
            })
        }
        return arr.toString()
    }

    private fun parseTemplates(json: String?): List<WorkoutTemplate>? {
        if (json.isNullOrBlank()) return null
        return try {
            val arr = JSONArray(json)
            val out = mutableListOf<WorkoutTemplate>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                out.add(
                    WorkoutTemplate(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        title = obj.getString("title"),
                        focus = MuscleGroup.fromNameOrDefault(obj.optString("focus")),
                        exercises = parseExercises(obj.optJSONArray("exercises")?.toString()).orEmpty()
                    )
                )
            }
            out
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
                    put("setRecords", serializeSetEntries(e.setRecords))
                    put("warmupRecords", serializeSetEntries(e.warmupRecords))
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
                    val sets = obj.optInt("completedSets", 0).coerceAtLeast(0)
                    val records = parseSetEntries(obj.optJSONArray("setRecords"))
                    val warmups = parseSetEntries(obj.optJSONArray("warmupRecords"))
                    if (sets > 0 || records.isNotEmpty() || warmups.isNotEmpty()) {
                        list.add(
                            WorkoutLogEntry(
                                dateKey = dateKey,
                                exerciseName = obj.getString("exerciseName"),
                                muscleGroup = MuscleGroup.fromNameOrDefault(obj.optString("muscleGroup")),
                                completedSets = sets.coerceAtLeast(records.size),
                                setRecords = records,
                                warmupRecords = warmups
                            )
                        )
                    }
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
