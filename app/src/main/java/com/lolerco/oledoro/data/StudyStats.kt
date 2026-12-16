package com.lolerco.oledoro.data

import android.content.Context
import android.content.SharedPreferences
import com.lolerco.oledoro.domain.TimerPhase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

data class DailyStudyStats(
    val date: String, // "YYYY-MM-DD"
    val focusTimeMs: Long = 0L,
    val breakTimeMs: Long = 0L
) {
    val totalTimeMs: Long get() = focusTimeMs + breakTimeMs
}

class AndroidStudyStatsRepository(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _updateTrigger = MutableStateFlow(0L)
    val updateTrigger: StateFlow<Long> = _updateTrigger.asStateFlow()

    private var hasUnsavedChanges = false
    private val inMemoryFocus = mutableMapOf<String, Long>()
    private val inMemoryBreak = mutableMapOf<String, Long>()
    private val logStore: SessionLogStore

    init {
        for ((key, value) in prefs.all) {
            if (value is Long) {
                if (key.endsWith("_focus")) {
                    val date = key.substringBeforeLast("_")
                    inMemoryFocus[date] = value
                } else if (key.endsWith("_break")) {
                    val date = key.substringBeforeLast("_")
                    inMemoryBreak[date] = value
                }
            }
        }
        val loadedLogs = SessionLogSerializer.deserialize(prefs.getString(KEY_SESSION_LOGS, null))
        logStore = SessionLogStore(initialLogs = loadedLogs)
    }

    @Synchronized
    fun flush() {
        if (!hasUnsavedChanges) return
        val editor = prefs.edit()
        for ((date, focus) in inMemoryFocus) {
            editor.putLong("${date}_focus", focus)
        }
        for ((date, brk) in inMemoryBreak) {
            editor.putLong("${date}_break", brk)
        }
        editor.putString(KEY_SESSION_LOGS, SessionLogSerializer.serialize(logStore.getLogs()))
        editor.apply()
        hasUnsavedChanges = false
    }

    @Synchronized
    fun recordTime(focusDeltaMs: Long, breakDeltaMs: Long, date: String = LocalDate.now().toString()) {
        if (focusDeltaMs <= 0L && breakDeltaMs <= 0L) return

        val currentFocus = inMemoryFocus[date] ?: prefs.getLong("${date}_focus", 0L)
        val currentBreak = inMemoryBreak[date] ?: prefs.getLong("${date}_break", 0L)

        inMemoryFocus[date] = currentFocus + focusDeltaMs
        inMemoryBreak[date] = currentBreak + breakDeltaMs
        hasUnsavedChanges = true
        _updateTrigger.value++
    }

    @Synchronized
    fun recordPhaseTick(phase: TimerPhase, deltaMs: Long, nowMs: Long = System.currentTimeMillis(), date: String = LocalDate.now().toString()) {
        if (deltaMs <= 0L) return
        when (phase) {
            TimerPhase.FOCUS -> recordTime(focusDeltaMs = deltaMs, breakDeltaMs = 0L, date = date)
            TimerPhase.SHORT_BREAK, TimerPhase.LONG_BREAK -> recordTime(focusDeltaMs = 0L, breakDeltaMs = deltaMs, date = date)
        }
        logStore.onSessionTick(phase = phase, deltaMs = deltaMs, nowMs = nowMs, date = date)
        hasUnsavedChanges = true
        _updateTrigger.value++
    }

    @Synchronized
    fun onSessionStarted(phase: TimerPhase, isResume: Boolean, nowMs: Long = System.currentTimeMillis(), date: String = LocalDate.now().toString()) {
        val finalizedPrevious = logStore.onSessionStarted(phase = phase, isResume = isResume, nowMs = nowMs, date = date)
        hasUnsavedChanges = true
        if (finalizedPrevious) {
            flush()
        }
        _updateTrigger.value++
    }

    @Synchronized
    fun onSessionPaused(nowMs: Long = System.currentTimeMillis()) {
        logStore.onSessionPaused(nowMs = nowMs)
        hasUnsavedChanges = true
        _updateTrigger.value++
    }

    @Synchronized
    fun onPhaseCompleted() {
        hasUnsavedChanges = true
        flush()
        _updateTrigger.value++
    }

    @Synchronized
    fun onSessionSkipped(
        previousPhase: TimerPhase,
        nextPhase: TimerPhase,
        autoStart: Boolean,
        wasCompleted: Boolean,
        nowMs: Long = System.currentTimeMillis(),
        date: String = LocalDate.now().toString()
    ) {
        val shouldFlush = logStore.onSessionSkipped(
            previousPhase = previousPhase,
            nextPhase = nextPhase,
            autoStart = autoStart,
            wasCompleted = wasCompleted,
            nowMs = nowMs,
            date = date
        )
        hasUnsavedChanges = true
        if (shouldFlush) {
            flush()
        }
        _updateTrigger.value++
    }

    @Synchronized
    fun onSessionReset(nowMs: Long = System.currentTimeMillis()) {
        val shouldFlush = logStore.onSessionReset(nowMs = nowMs)
        hasUnsavedChanges = true
        if (shouldFlush) {
            flush()
        }
        _updateTrigger.value++
    }

    @Synchronized
    fun editLogDuration(logId: String, newDurationMs: Long, nowMs: Long = System.currentTimeMillis()): Pair<SessionLogEditDelta, Boolean>? {
        val delta = logStore.updateLogDuration(logId = logId, newDurationMs = newDurationMs, nowMs = nowMs) ?: return null
        applyDailyStatDelta(delta.date, delta.phase, delta.deltaMs)
        hasUnsavedChanges = true
        flush()
        _updateTrigger.value++
        return Pair(delta, logStore.isFromCurrentRun(logId))
    }

    @Synchronized
    fun deleteLog(logId: String): Pair<SessionLogEditDelta, Boolean>? {
        val isCurrentRun = logStore.isFromCurrentRun(logId)
        val delta = logStore.deleteLog(logId = logId) ?: return null
        applyDailyStatDelta(delta.date, delta.phase, delta.deltaMs)
        hasUnsavedChanges = true
        flush()
        _updateTrigger.value++
        return Pair(delta, isCurrentRun)
    }

    private fun applyDailyStatDelta(date: String, phase: TimerPhase, deltaMs: Long) {
        when (phase) {
            TimerPhase.FOCUS -> {
                val current = inMemoryFocus[date] ?: prefs.getLong("${date}_focus", 0L)
                inMemoryFocus[date] = (current + deltaMs).coerceAtLeast(0L)
            }
            TimerPhase.SHORT_BREAK, TimerPhase.LONG_BREAK -> {
                val current = inMemoryBreak[date] ?: prefs.getLong("${date}_break", 0L)
                inMemoryBreak[date] = (current + deltaMs).coerceAtLeast(0L)
            }
        }
    }

    @Synchronized
    fun getSessionLogs(): List<SessionLog> = logStore.getLogs()

    @Synchronized
    fun getHighlightedLogId(): String? = logStore.getHighlightedLogId()

    @Synchronized
    fun getDailyStats(date: String): DailyStudyStats {
        val focus = inMemoryFocus[date] ?: prefs.getLong("${date}_focus", 0L)
        val brk = inMemoryBreak[date] ?: prefs.getLong("${date}_break", 0L)
        return DailyStudyStats(date = date, focusTimeMs = focus, breakTimeMs = brk)
    }

    @Synchronized
    fun getRecentDays(days: Int = 7): List<DailyStudyStats> {
        val today = LocalDate.now()
        return (days - 1 downTo 0).map { offset ->
            val dateStr = today.minusDays(offset.toLong()).toString()
            getDailyStats(dateStr)
        }
    }

    @Synchronized
    fun getAllTrackedDays(): List<DailyStudyStats> {
        val dates = (prefs.all.keys
            .filter { it.endsWith("_focus") || it.endsWith("_break") }
            .map { it.substringBeforeLast("_") } + inMemoryFocus.keys + inMemoryBreak.keys)
            .distinct()
            .sorted()
        val stats = dates.map { getDailyStats(it) }.filter { it.focusTimeMs > 0L || it.breakTimeMs > 0L }
        return if (stats.isEmpty()) {
            listOf(getDailyStats(LocalDate.now().toString()))
        } else {
            stats
        }
    }

    @Synchronized
    fun getTotalStats(): Pair<Long, Long> {
        val dates = (prefs.all.keys
            .filter { it.endsWith("_focus") || it.endsWith("_break") }
            .map { it.substringBeforeLast("_") } + inMemoryFocus.keys + inMemoryBreak.keys)
            .distinct()
        var totalFocus = 0L
        var totalBreak = 0L
        for (date in dates) {
            val stat = getDailyStats(date)
            totalFocus += stat.focusTimeMs
            totalBreak += stat.breakTimeMs
        }
        return Pair(totalFocus, totalBreak)
    }

    companion object {
        private const val PREFS_NAME = "oledoro_study_stats"
        private const val KEY_SESSION_LOGS = "session_logs"
    }
}
