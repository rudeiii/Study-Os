package com.example.service

import android.content.Context
import android.os.SystemClock

/**
 * Persists stopwatch and countdown timer state using monotonic SystemClock.elapsedRealtime()
 * plus wall-clock fallback so elapsed/remaining time stays exact across app minimization,
 * screen lock, navigation, and process restart.
 */
data class PersistedStopwatchState(
    val running: Boolean = false,
    val accumulatedMs: Long = 0L,
    val lastStartedElapsedRealtimeMs: Long = 0L,
    val sessionStartedWallMs: Long = 0L,
    val subjectId: String = "",
    val subjectName: String = "",
    val chapterId: String = "",
    val chapterName: String = "",
    val topicId: String = "",
    val topicName: String = "",
    val linkedTaskId: String = "",
    val lapSeconds: List<Long> = emptyList()
) {
    fun currentElapsedMs(nowElapsedRealtime: Long = SystemClock.elapsedRealtime()): Long {
        if (!running) return accumulatedMs.coerceAtLeast(0L)
        val delta = (nowElapsedRealtime - lastStartedElapsedRealtimeMs).coerceAtLeast(0L)
        return (accumulatedMs + delta).coerceAtLeast(0L)
    }
}

data class PersistedCountdownState(
    val running: Boolean = false,
    val breakMode: Boolean = false,
    val totalDurationMs: Long = 25 * 60_000L,
    val remainingAtPauseMs: Long = 25 * 60_000L,
    val endElapsedRealtimeMs: Long = 0L,
    val sessionStartedWallMs: Long = 0L,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val autoBreakMinutes: Int = 5,
    val subjectName: String = "",
    val chapterName: String = "",
    val topicName: String = "",
    val linkedTaskId: String = ""
) {
    fun currentRemainingMs(nowElapsedRealtime: Long = SystemClock.elapsedRealtime()): Long {
        return if (running) {
            (endElapsedRealtimeMs - nowElapsedRealtime).coerceAtLeast(0L)
        } else {
            remainingAtPauseMs.coerceAtLeast(0L)
        }
    }
}

class TimerPersistenceStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadStopwatch(): PersistedStopwatchState {
        val lapsRaw = prefs.getString("sw_laps", "").orEmpty()
        val laps = if (lapsRaw.isBlank()) emptyList() else lapsRaw.split(",").mapNotNull { it.toLongOrNull() }
        return PersistedStopwatchState(
            running = prefs.getBoolean("sw_running", false),
            accumulatedMs = prefs.getLong("sw_accum_ms", 0L),
            lastStartedElapsedRealtimeMs = prefs.getLong("sw_last_elapsed", 0L),
            sessionStartedWallMs = prefs.getLong("sw_start_wall", 0L),
            subjectId = prefs.getString("sw_sub_id", "").orEmpty(),
            subjectName = prefs.getString("sw_sub_name", "").orEmpty(),
            chapterId = prefs.getString("sw_chap_id", "").orEmpty(),
            chapterName = prefs.getString("sw_chap_name", "").orEmpty(),
            topicId = prefs.getString("sw_top_id", "").orEmpty(),
            topicName = prefs.getString("sw_top_name", "").orEmpty(),
            linkedTaskId = prefs.getString("sw_task_id", "").orEmpty(),
            lapSeconds = laps
        )
    }

    fun saveStopwatch(state: PersistedStopwatchState) {
        prefs.edit()
            .putBoolean("sw_running", state.running)
            .putLong("sw_accum_ms", state.accumulatedMs)
            .putLong("sw_last_elapsed", state.lastStartedElapsedRealtimeMs)
            .putLong("sw_start_wall", state.sessionStartedWallMs)
            .putString("sw_sub_id", state.subjectId)
            .putString("sw_sub_name", state.subjectName)
            .putString("sw_chap_id", state.chapterId)
            .putString("sw_chap_name", state.chapterName)
            .putString("sw_top_id", state.topicId)
            .putString("sw_top_name", state.topicName)
            .putString("sw_task_id", state.linkedTaskId)
            .putString("sw_laps", state.lapSeconds.joinToString(","))
            .apply()
    }

    fun loadCountdown(): PersistedCountdownState = PersistedCountdownState(
        running = prefs.getBoolean("cd_running", false),
        breakMode = prefs.getBoolean("cd_break", false),
        totalDurationMs = prefs.getLong("cd_total_ms", 25 * 60_000L),
        remainingAtPauseMs = prefs.getLong("cd_rem_ms", 25 * 60_000L),
        endElapsedRealtimeMs = prefs.getLong("cd_end_elapsed", 0L),
        sessionStartedWallMs = prefs.getLong("cd_start_wall", 0L),
        soundEnabled = prefs.getBoolean("cd_sound", true),
        vibrationEnabled = prefs.getBoolean("cd_vibe", true),
        autoBreakMinutes = prefs.getInt("cd_break_min", 5),
        subjectName = prefs.getString("cd_sub_name", "").orEmpty(),
        chapterName = prefs.getString("cd_chap_name", "").orEmpty(),
        topicName = prefs.getString("cd_top_name", "").orEmpty(),
        linkedTaskId = prefs.getString("cd_task_id", "").orEmpty()
    )

    fun saveCountdown(state: PersistedCountdownState) {
        prefs.edit()
            .putBoolean("cd_running", state.running)
            .putBoolean("cd_break", state.breakMode)
            .putLong("cd_total_ms", state.totalDurationMs)
            .putLong("cd_rem_ms", state.remainingAtPauseMs)
            .putLong("cd_end_elapsed", state.endElapsedRealtimeMs)
            .putLong("cd_start_wall", state.sessionStartedWallMs)
            .putBoolean("cd_sound", state.soundEnabled)
            .putBoolean("cd_vibe", state.vibrationEnabled)
            .putInt("cd_break_min", state.autoBreakMinutes)
            .putString("cd_sub_name", state.subjectName)
            .putString("cd_chap_name", state.chapterName)
            .putString("cd_top_name", state.topicName)
            .putString("cd_task_id", state.linkedTaskId)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "study_os_timer_prefs"
    }
}
