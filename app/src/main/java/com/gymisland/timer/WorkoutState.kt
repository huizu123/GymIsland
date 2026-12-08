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

enum class TimerPhase {
    IDLE,      // 未开始训练
    WORKING,   // 正在做这一组
    RESTING,   // 组间歇倒计时中
    ALERTING   // 休息结束，灵动岛变大提醒中
}

data class ExerciseItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val totalSets: Int,
    val restSeconds: Int
)

data class WorkoutState(
    val exercises: List<ExerciseItem> = defaultExercises(),
    val currentExerciseIndex: Int = 0,
    val currentSet: Int = 1,
    val phase: TimerPhase = TimerPhase.IDLE,
    val restDurationSec: Int = 90,
    val remainingMs: Long = 90_000L,
    val targetEndRealtimeMs: Long = 0L,
    val islandEnabled: Boolean = true,
    val islandOffsetYDp: Int = 6,
    val soundEnabled: Boolean = true,
    val vibrateEnabled: Boolean = true,
    val isAppInForeground: Boolean = false
) {
    val currentExercise: ExerciseItem?
        get() = exercises.getOrNull(currentExerciseIndex)

    val progressFraction: Float
        get() {
            if (phase != TimerPhase.RESTING || restDurationSec <= 0) return 0f
            val totalMs = restDurationSec * 1000L
            return ((totalMs - remainingMs).toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
        }
}

fun defaultExercises(): List<ExerciseItem> = listOf(
    ExerciseItem(name = "杠铃卧推", totalSets = 4, restSeconds = 90),
    ExerciseItem(name = "杠铃深蹲", totalSets = 4, restSeconds = 120),
    ExerciseItem(name = "高位下拉", totalSets = 4, restSeconds = 60),
    ExerciseItem(name = "哑铃侧平举", totalSets = 4, restSeconds = 45),
    ExerciseItem(name = "罗马尼亚硬拉", totalSets = 4, restSeconds = 120)
)

fun formatCountdown(ms: Long): String {
    val totalSeconds = ((ms + 999L) / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%02d:%02d".format(minutes, seconds)
}

object WorkoutStore {
    private const val PREFS_NAME = "gym_island_prefs"
    private const val KEY_EXERCISES = "exercises_json"
    private const val KEY_OFFSET_Y = "island_offset_y_dp"
    private const val KEY_SOUND = "sound_enabled"
    private const val KEY_VIBRATE = "vibrate_enabled"

    private val _state = MutableStateFlow(WorkoutState())
    val state: StateFlow<WorkoutState> = _state.asStateFlow()

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedJson = prefs.getString(KEY_EXERCISES, null)
            val exercises = parseExercises(savedJson) ?: defaultExercises()
            val offsetY = prefs.getInt(KEY_OFFSET_Y, 6)
            val sound = prefs.getBoolean(KEY_SOUND, true)
            val vibrate = prefs.getBoolean(KEY_VIBRATE, true)
            val firstRest = exercises.firstOrNull()?.restSeconds ?: 90

            _state.value = WorkoutState(
                exercises = exercises,
                currentExerciseIndex = 0,
                currentSet = 1,
                phase = TimerPhase.IDLE,
                restDurationSec = firstRest,
                remainingMs = firstRest * 1000L,
                islandOffsetYDp = offsetY,
                soundEnabled = sound,
                vibrateEnabled = vibrate,
                isAppInForeground = _state.value.isAppInForeground
            )
            initialized = true
        }
    }

    private fun savePrefs(context: Context) {
        val current = _state.value
        val arr = JSONArray()
        current.exercises.forEach { ex ->
            arr.put(
                JSONObject().apply {
                    put("id", ex.id)
                    put("name", ex.name)
                    put("totalSets", ex.totalSets)
                    put("restSeconds", ex.restSeconds)
                }
            )
        }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_EXERCISES, arr.toString())
            .putInt(KEY_OFFSET_Y, current.islandOffsetYDp)
            .putBoolean(KEY_SOUND, current.soundEnabled)
            .putBoolean(KEY_VIBRATE, current.vibrateEnabled)
            .apply()
    }

    private fun parseExercises(json: String?): List<ExerciseItem>? {
        if (json.isNullOrBlank()) return null
        return try {
            val arr = JSONArray(json)
            val list = mutableListOf<ExerciseItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    ExerciseItem(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        name = obj.getString("name"),
                        totalSets = obj.getInt("totalSets").coerceIn(1, 20),
                        restSeconds = obj.getInt("restSeconds").coerceIn(10, 600)
                    )
                )
            }
            if (list.isEmpty()) null else list
        } catch (_: Exception) {
            null
        }
    }

    fun setAppForeground(inForeground: Boolean) {
        _state.update { it.copy(isAppInForeground = inForeground) }
    }

    fun selectExercise(index: Int) {
        _state.update { s ->
            val target = s.exercises.getOrNull(index) ?: return@update s
            s.copy(
                currentExerciseIndex = index,
                currentSet = 1,
                phase = if (s.phase == TimerPhase.IDLE) TimerPhase.IDLE else TimerPhase.WORKING,
                restDurationSec = target.restSeconds,
                remainingMs = target.restSeconds * 1000L,
                targetEndRealtimeMs = 0L
            )
        }
    }

    fun addExercise(context: Context, name: String, totalSets: Int, restSeconds: Int) {
        val cleanName = name.trim().ifEmpty { "自定义动作" }
        val newItem = ExerciseItem(
            name = cleanName,
            totalSets = totalSets.coerceIn(1, 20),
            restSeconds = restSeconds.coerceIn(10, 600)
        )
        _state.update { s ->
            val updated = s.exercises + newItem
            s.copy(exercises = updated)
        }
        savePrefs(context)
    }

    fun removeExercise(context: Context, id: String) {
        _state.update { s ->
            if (s.exercises.size <= 1) return@update s
            val updated = s.exercises.filterNot { it.id == id }
            val newIndex = s.currentExerciseIndex.coerceIn(0, updated.lastIndex)
            val currentEx = updated[newIndex]
            s.copy(
                exercises = updated,
                currentExerciseIndex = newIndex,
                currentSet = s.currentSet.coerceIn(1, currentEx.totalSets),
                restDurationSec = currentEx.restSeconds
            )
        }
        savePrefs(context)
    }

    fun setIslandEnabled(enabled: Boolean) {
        _state.update { it.copy(islandEnabled = enabled) }
    }

    fun setIslandOffsetY(context: Context, offsetDp: Int) {
        _state.update { it.copy(islandOffsetYDp = offsetDp.coerceIn(0, 80)) }
        savePrefs(context)
    }

    fun setSoundEnabled(context: Context, enabled: Boolean) {
        _state.update { it.copy(soundEnabled = enabled) }
        savePrefs(context)
    }

    fun setVibrateEnabled(context: Context, enabled: Boolean) {
        _state.update { it.copy(vibrateEnabled = enabled) }
        savePrefs(context)
    }

    fun startWorkout() {
        _state.update { s ->
            val ex = s.currentExercise ?: return@update s
            s.copy(
                phase = TimerPhase.WORKING,
                restDurationSec = ex.restSeconds,
                remainingMs = ex.restSeconds * 1000L,
                targetEndRealtimeMs = 0L
            )
        }
    }

    fun startRest(customSeconds: Int? = null) {
        val now = SystemClock.elapsedRealtime()
        _state.update { s ->
            val ex = s.currentExercise ?: return@update s
            val sec = (customSeconds ?: ex.restSeconds).coerceIn(5, 600)
            val durationMs = sec * 1000L
            s.copy(
                phase = TimerPhase.RESTING,
                restDurationSec = sec,
                remainingMs = durationMs,
                targetEndRealtimeMs = now + durationMs
            )
        }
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
            if (s.currentSet < ex.totalSets) {
                s.copy(
                    currentSet = s.currentSet + 1,
                    phase = TimerPhase.WORKING,
                    restDurationSec = ex.restSeconds,
                    remainingMs = ex.restSeconds * 1000L,
                    targetEndRealtimeMs = 0L
                )
            } else {
                val nextIndex = (s.currentExerciseIndex + 1) % s.exercises.size
                val nextEx = s.exercises[nextIndex]
                s.copy(
                    currentExerciseIndex = nextIndex,
                    currentSet = 1,
                    phase = TimerPhase.WORKING,
                    restDurationSec = nextEx.restSeconds,
                    remainingMs = nextEx.restSeconds * 1000L,
                    targetEndRealtimeMs = 0L
                )
            }
        }
    }

    fun stopWorkout() {
        _state.update { s ->
            val ex = s.currentExercise
            val rest = ex?.restSeconds ?: 90
            s.copy(
                phase = TimerPhase.IDLE,
                currentSet = 1,
                restDurationSec = rest,
                remainingMs = rest * 1000L,
                targetEndRealtimeMs = 0L
            )
        }
    }
}
