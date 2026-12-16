package com.lolerco.oledoro.domain

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class TimerEngine(
    var focusDurationMs: Long = DEFAULT_FOCUS_DURATION_MS,
    var shortBreakDurationMs: Long = DEFAULT_SHORT_BREAK_DURATION_MS,
    var longBreakDurationMs: Long = DEFAULT_LONG_BREAK_DURATION_MS,
    var totalRounds: Int = DEFAULT_TOTAL_ROUNDS,
    private val coroutineScope: CoroutineScope? = null,
    initialState: TimerState? = null,
    var onTimeAccumulated: ((focusDeltaMs: Long, breakDeltaMs: Long) -> Unit)? = null,
    var onPhaseTimeAccumulated: ((phase: TimerPhase, deltaMs: Long) -> Unit)? = null,
    var onSessionStarted: ((phase: TimerPhase, isResume: Boolean) -> Unit)? = null,
    var onSessionPaused: ((phase: TimerPhase) -> Unit)? = null,
    var onSessionSkipped: ((previousPhase: TimerPhase, nextPhase: TimerPhase, autoStart: Boolean, wasCompleted: Boolean) -> Unit)? = null,
    var onSessionReset: ((phase: TimerPhase) -> Unit)? = null,
    var onPhaseCompleted: ((phase: TimerPhase) -> Unit)? = null
) {
    companion object {
        const val DEFAULT_FOCUS_DURATION_MS = 25 * 60 * 1000L
        const val DEFAULT_SHORT_BREAK_DURATION_MS = 5 * 60 * 1000L
        const val DEFAULT_LONG_BREAK_DURATION_MS = 15 * 60 * 1000L
        const val DEFAULT_TOTAL_ROUNDS = 4
    }

    private val _state = MutableStateFlow(
        initialState ?: TimerState(
            phase = TimerPhase.FOCUS,
            status = TimerStatus.IDLE,
            targetDurationMs = focusDurationMs,
            remainingMs = focusDurationMs,
            currentRound = 1,
            totalRounds = totalRounds,
            completedFocusCount = 0,
            focusDurationMs = focusDurationMs,
            shortBreakDurationMs = shortBreakDurationMs,
            longBreakDurationMs = longBreakDurationMs,
            totalFocusTimeMs = 0L,
            totalBreakTimeMs = 0L
        )
    )
    val state: StateFlow<TimerState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<TimerEvent>(replay = 0, extraBufferCapacity = 64)
    val events: SharedFlow<TimerEvent> = _events.asSharedFlow()

    // Accumulated time tracking (not persisted, session-only)
    private var _totalFocusTimeMs: Long = 0L
    private var _totalBreakTimeMs: Long = 0L
    var totalFocusTimeMs: Long = 0L
        get() = _totalFocusTimeMs
        private set
    var totalBreakTimeMs: Long = 0L
        get() = _totalBreakTimeMs
        private set

    private var completedFocusCount: Int = initialState?.completedFocusCount ?: 0

    private var activeScope: CoroutineScope? = coroutineScope
    private var tickerJob: Job? = null

    private var lastTickTime: Long = 0L

    @Synchronized
    fun syncTime(): Long {
        val current = _state.value
        if (current.status != TimerStatus.RUNNING && current.status != TimerStatus.OVERTIME) {
            return 0L
        }
        val now = System.currentTimeMillis()
        if (lastTickTime <= 0L) {
            lastTickTime = now
            return 0L
        }
        val delta = (now - lastTickTime).coerceAtLeast(0L)
        if (delta > 0L) {
            lastTickTime = now
            tick(delta)
        }
        return delta
    }

    @Synchronized
    fun start() {
        val current = _state.value
        if (current.status == TimerStatus.RUNNING || current.status == TimerStatus.OVERTIME) {
            activeScope?.let { scope ->
                ensureTickerRunning(scope)
            }
            return
        }
        val isResume = current.status == TimerStatus.PAUSED
        val newStatus = if (current.remainingMs <= 0L) TimerStatus.OVERTIME else TimerStatus.RUNNING
        _state.value = current.copy(status = newStatus)
        lastTickTime = System.currentTimeMillis()
        onSessionStarted?.invoke(current.phase, isResume)

        activeScope?.let { scope ->
            ensureTickerRunning(scope)
        }
    }

    private fun ensureTickerRunning(scope: CoroutineScope, tickIntervalMs: Long = 1000L) {
        if (tickerJob == null || tickerJob?.isActive == false) {
            if (lastTickTime == 0L) {
                lastTickTime = System.currentTimeMillis()
            }
            tickerJob = scope.launch {
                while (isActive) {
                    delay(tickIntervalMs)
                    syncTime()
                }
            }
        }
    }

    @Synchronized
    fun pause() {
        val current = _state.value
        if (current.status == TimerStatus.RUNNING || current.status == TimerStatus.OVERTIME) {
            syncTime()
            val updated = _state.value.copy(status = TimerStatus.PAUSED)
            _state.value = updated
            lastTickTime = 0L
            tickerJob?.cancel()
            tickerJob = null
            onSessionPaused?.invoke(updated.phase)
        }
    }

    @Synchronized
    fun reset() {
        lastTickTime = 0L
        tickerJob?.cancel()
        tickerJob = null
        val current = _state.value
        val hadActivity = current.status != TimerStatus.IDLE || current.remainingMs != current.targetDurationMs
        _state.value = current.copy(
            status = TimerStatus.IDLE,
            remainingMs = current.targetDurationMs
        )
        if (hadActivity) {
            onSessionReset?.invoke(current.phase)
        }
    }

    @Synchronized
    fun resetAll() {
        lastTickTime = 0L
        tickerJob?.cancel()
        tickerJob = null
        completedFocusCount = 0
        _totalFocusTimeMs = 0L
        _totalBreakTimeMs = 0L
        _state.value = TimerState(
            phase = TimerPhase.FOCUS,
            status = TimerStatus.IDLE,
            targetDurationMs = focusDurationMs,
            remainingMs = focusDurationMs,
            currentRound = 1,
            totalRounds = totalRounds,
            completedFocusCount = 0,
            focusDurationMs = focusDurationMs,
            shortBreakDurationMs = shortBreakDurationMs,
            longBreakDurationMs = longBreakDurationMs,
            totalFocusTimeMs = 0L,
            totalBreakTimeMs = 0L
        )
    }

    /**
     * Advances to the next phase in the cycle progression:
     * Focus 1 -> Short Break 1 -> ... -> Focus N -> Long Break -> Focus 1 ...
     */
    @Synchronized
    fun nextPhase(autoStart: Boolean = false) {
        val current = _state.value
        val initialStatus = if (autoStart) TimerStatus.RUNNING else TimerStatus.IDLE

        when (current.phase) {
            TimerPhase.FOCUS -> {
                completedFocusCount++
                val isLongBreak = (completedFocusCount % totalRounds == 0)
                val nextPhase = if (isLongBreak) TimerPhase.LONG_BREAK else TimerPhase.SHORT_BREAK
                val targetDuration = if (isLongBreak) longBreakDurationMs else shortBreakDurationMs

                _state.value = current.copy(
                    phase = nextPhase,
                    status = initialStatus,
                    targetDurationMs = targetDuration,
                    remainingMs = targetDuration,
                    completedFocusCount = completedFocusCount,
                    totalRounds = totalRounds,
                    focusDurationMs = focusDurationMs,
                    shortBreakDurationMs = shortBreakDurationMs,
                    longBreakDurationMs = longBreakDurationMs,
                    totalFocusTimeMs = _totalFocusTimeMs,
                    totalBreakTimeMs = _totalBreakTimeMs
                )
            }
            TimerPhase.SHORT_BREAK -> {
                val nextRound = (current.currentRound % totalRounds) + 1
                _state.value = current.copy(
                    phase = TimerPhase.FOCUS,
                    status = initialStatus,
                    targetDurationMs = focusDurationMs,
                    remainingMs = focusDurationMs,
                    currentRound = nextRound,
                    completedFocusCount = completedFocusCount,
                    totalRounds = totalRounds,
                    focusDurationMs = focusDurationMs,
                    shortBreakDurationMs = shortBreakDurationMs,
                    longBreakDurationMs = longBreakDurationMs,
                    totalFocusTimeMs = _totalFocusTimeMs,
                    totalBreakTimeMs = _totalBreakTimeMs
                )
            }
            TimerPhase.LONG_BREAK -> {
                completedFocusCount = 0
                _state.value = current.copy(
                    phase = TimerPhase.FOCUS,
                    status = initialStatus,
                    targetDurationMs = focusDurationMs,
                    remainingMs = focusDurationMs,
                    currentRound = 1,
                    completedFocusCount = 0,
                    totalRounds = totalRounds,
                    focusDurationMs = focusDurationMs,
                    shortBreakDurationMs = shortBreakDurationMs,
                    longBreakDurationMs = longBreakDurationMs,
                    totalFocusTimeMs = _totalFocusTimeMs,
                    totalBreakTimeMs = _totalBreakTimeMs
                )
            }
        }

        val newPhase = _state.value.phase
        val wasCompleted = current.isOvertime || current.remainingMs <= 0L
        onSessionSkipped?.invoke(current.phase, newPhase, autoStart, wasCompleted)

        if (autoStart) {
            lastTickTime = System.currentTimeMillis()
            activeScope?.let { scope ->
                ensureTickerRunning(scope)
            }
        } else {
            lastTickTime = 0L
            tickerJob?.cancel()
            tickerJob = null
        }
    }

    @Synchronized
    fun updateDurations(
        focusMinutes: Int,
        shortBreakMinutes: Int,
        longBreakMinutes: Int,
        breakInterval: Int
    ) {
        this.focusDurationMs = focusMinutes * 60 * 1000L
        this.shortBreakDurationMs = shortBreakMinutes * 60 * 1000L
        this.longBreakDurationMs = longBreakMinutes * 60 * 1000L
        this.totalRounds = breakInterval

        val current = _state.value
        val newTarget = when (current.phase) {
            TimerPhase.FOCUS -> this.focusDurationMs
            TimerPhase.SHORT_BREAK -> this.shortBreakDurationMs
            TimerPhase.LONG_BREAK -> this.longBreakDurationMs
        }
        val newRemaining = if (current.status == TimerStatus.IDLE) newTarget else current.remainingMs

        _state.value = current.copy(
            targetDurationMs = if (current.status == TimerStatus.IDLE) newTarget else current.targetDurationMs,
            remainingMs = newRemaining,
            totalRounds = this.totalRounds,
            focusDurationMs = this.focusDurationMs,
            shortBreakDurationMs = this.shortBreakDurationMs,
            longBreakDurationMs = this.longBreakDurationMs,
            totalFocusTimeMs = _totalFocusTimeMs,
            totalBreakTimeMs = _totalBreakTimeMs
        )
    }

    @Synchronized
    fun tick(deltaMs: Long = 1000L) {
        if (deltaMs <= 0L) return
        val current = _state.value
        if (current.status != TimerStatus.RUNNING && current.status != TimerStatus.OVERTIME) {
            return
        }

        val wasPositive = current.remainingMs > 0L
        val newRemainingMs = current.remainingMs - deltaMs
        val reachedZeroOrOvertime = wasPositive && (newRemainingMs <= 0L)
        val newStatus = if (newRemainingMs <= 0L) TimerStatus.OVERTIME else TimerStatus.RUNNING

        // Accumulate time for the current phase
        when (current.phase) {
            TimerPhase.FOCUS -> {
                _totalFocusTimeMs += deltaMs
                onTimeAccumulated?.invoke(deltaMs, 0L)
            }
            TimerPhase.SHORT_BREAK, TimerPhase.LONG_BREAK -> {
                _totalBreakTimeMs += deltaMs
                onTimeAccumulated?.invoke(0L, deltaMs)
            }
        }
        onPhaseTimeAccumulated?.invoke(current.phase, deltaMs)

        _state.value = current.copy(
            remainingMs = newRemainingMs,
            status = newStatus,
            totalFocusTimeMs = _totalFocusTimeMs,
            totalBreakTimeMs = _totalBreakTimeMs
        )

        if (reachedZeroOrOvertime) {
            onPhaseCompleted?.invoke(current.phase)
            _events.tryEmit(TimerEvent.PhaseCompleted(current.phase))
        }
    }

    @Synchronized
    fun adjustSessionTotals(phase: TimerPhase, deltaMs: Long) {
        if (deltaMs == 0L) return
        when (phase) {
            TimerPhase.FOCUS -> _totalFocusTimeMs = (_totalFocusTimeMs + deltaMs).coerceAtLeast(0L)
            TimerPhase.SHORT_BREAK, TimerPhase.LONG_BREAK -> _totalBreakTimeMs = (_totalBreakTimeMs + deltaMs).coerceAtLeast(0L)
        }
        _state.value = _state.value.copy(
            totalFocusTimeMs = _totalFocusTimeMs,
            totalBreakTimeMs = _totalBreakTimeMs
        )
    }

    fun startTicker(coroutineScope: CoroutineScope, tickIntervalMs: Long = 1000L): Job {
        if (this.activeScope != coroutineScope || tickerJob?.isActive != true) {
            tickerJob?.cancel()
            tickerJob = null
            this.activeScope = coroutineScope
        }
        start()
        ensureTickerRunning(coroutineScope, tickIntervalMs)
        return tickerJob ?: coroutineScope.launch { }
    }

    fun stopTicker() {
        lastTickTime = 0L
        tickerJob?.cancel()
        tickerJob = null
    }
}