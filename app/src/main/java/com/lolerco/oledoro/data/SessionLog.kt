package com.lolerco.oledoro.data

import com.lolerco.oledoro.domain.TimerPhase
import java.time.LocalDate
import java.util.UUID

enum class SessionLogStatus {
    ACTIVE,
    PAUSED,
    DONE
}

data class SessionLog(
    val id: String,
    val date: String,
    val phase: TimerPhase,
    val durationMs: Long,
    val startedAtMs: Long,
    val updatedAtMs: Long,
    val status: SessionLogStatus,
    val wasSkipped: Boolean = false
)

data class SessionLogEditDelta(
    val logId: String,
    val date: String,
    val phase: TimerPhase,
    val deltaMs: Long
)

object SessionLogSerializer {
    private const val FIELD_SEPARATOR = "|"

    fun serialize(logs: List<SessionLog>): String {
        return logs.joinToString("\n") { log ->
            listOf(
                log.id.replace(FIELD_SEPARATOR, "_").replace("\n", " "),
                log.date,
                log.phase.name,
                log.durationMs.toString(),
                log.startedAtMs.toString(),
                log.updatedAtMs.toString(),
                log.status.name,
                log.wasSkipped.toString()
            ).joinToString(FIELD_SEPARATOR)
        }
    }

    fun deserialize(raw: String?): List<SessionLog> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence()
            .mapNotNull { line -> parseLine(line) }
            .toList()
    }

    private fun parseLine(line: String): SessionLog? {
        if (line.isBlank()) return null
        val parts = line.split(FIELD_SEPARATOR)
        if (parts.size < 8) return null
        return try {
            val id = parts[0]
            val date = parts[1]
            val phase = TimerPhase.valueOf(parts[2])
            val durationMs = parts[3].toLong().coerceAtLeast(0L)
            val startedAtMs = parts[4].toLong()
            val updatedAtMs = parts[5].toLong()
            val status = SessionLogStatus.valueOf(parts[6])
            val wasSkipped = parts[7].toBoolean()
            SessionLog(
                id = id,
                date = date,
                phase = phase,
                durationMs = durationMs,
                startedAtMs = startedAtMs,
                updatedAtMs = updatedAtMs,
                status = status,
                wasSkipped = wasSkipped
            )
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Manages session logs in memory and tracks whether unpersisted changes should be flushed.
 * Keeps logs newest-first. Only signals persistence when a session is finalized (done)
 * or explicitly edited/deleted by the user.
 */
class SessionLogStore(
    initialLogs: List<SessionLog> = emptyList(),
    private val maxLogs: Int = DEFAULT_MAX_LOGS
) {
    private val _logs = mutableListOf<SessionLog>()
    private val currentRunLogIds = mutableSetOf<String>()

    var currentSessionId: String? = null
        private set

    init {
        // Normalize any dangling ACTIVE/PAUSED logs loaded from a previous process into DONE
        val normalized = initialLogs
            .sortedByDescending { it.startedAtMs }
            .take(maxLogs)
            .map { log ->
                if (log.status != SessionLogStatus.DONE) {
                    log.copy(status = SessionLogStatus.DONE)
                } else {
                    log
                }
            }
        _logs.addAll(normalized)
    }

    @Synchronized
    fun getLogs(): List<SessionLog> = _logs.toList()

    @Synchronized
    fun getHighlightedLogId(): String? {
        val activeId = currentSessionId
        if (activeId != null && _logs.any { it.id == activeId }) {
            return activeId
        }
        return _logs.firstOrNull()?.id
    }

    @Synchronized
    fun isFromCurrentRun(logId: String): Boolean = logId in currentRunLogIds

    /**
     * Starts a new session log or resumes the current paused session log.
     * Returns true if a previous dangling session had to be finalized (requiring flush).
     */
    @Synchronized
    fun onSessionStarted(
        phase: TimerPhase,
        isResume: Boolean,
        nowMs: Long = System.currentTimeMillis(),
        date: String = LocalDate.now().toString()
    ): Boolean {
        val existingIdx = currentSessionId?.let { id -> _logs.indexOfFirst { it.id == id } } ?: -1
        if (existingIdx >= 0) {
            val existing = _logs[existingIdx]
            if (existing.phase == phase && (isResume || existing.status == SessionLogStatus.PAUSED || existing.status == SessionLogStatus.ACTIVE)) {
                _logs[existingIdx] = existing.copy(
                    status = SessionLogStatus.ACTIVE,
                    updatedAtMs = nowMs
                )
                return false
            }
            // Different phase was somehow active/paused: finalize it before starting the new one
            _logs[existingIdx] = existing.copy(
                status = SessionLogStatus.DONE,
                updatedAtMs = nowMs
            )
            currentSessionId = null
            createNewActiveLog(phase, nowMs, date)
            return true
        }

        createNewActiveLog(phase, nowMs, date)
        return false
    }

    private fun createNewActiveLog(phase: TimerPhase, nowMs: Long, date: String): SessionLog {
        val newLog = SessionLog(
            id = UUID.randomUUID().toString(),
            date = date,
            phase = phase,
            durationMs = 0L,
            startedAtMs = nowMs,
            updatedAtMs = nowMs,
            status = SessionLogStatus.ACTIVE,
            wasSkipped = false
        )
        _logs.add(0, newLog)
        trimToMax()
        currentSessionId = newLog.id
        currentRunLogIds.add(newLog.id)
        return newLog
    }

    @Synchronized
    fun onSessionTick(
        phase: TimerPhase,
        deltaMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        date: String = LocalDate.now().toString()
    ) {
        if (deltaMs <= 0L) return
        val existingIdx = currentSessionId?.let { id -> _logs.indexOfFirst { it.id == id } } ?: -1
        if (existingIdx >= 0) {
            val existing = _logs[existingIdx]
            _logs[existingIdx] = existing.copy(
                durationMs = existing.durationMs + deltaMs,
                updatedAtMs = nowMs,
                status = SessionLogStatus.ACTIVE
            )
        } else {
            val created = createNewActiveLog(phase, nowMs, date)
            _logs[0] = created.copy(durationMs = deltaMs)
        }
    }

    @Synchronized
    fun onSessionPaused(nowMs: Long = System.currentTimeMillis()) {
        val existingIdx = currentSessionId?.let { id -> _logs.indexOfFirst { it.id == id } } ?: -1
        if (existingIdx >= 0) {
            val existing = _logs[existingIdx]
            _logs[existingIdx] = existing.copy(
                status = SessionLogStatus.PAUSED,
                updatedAtMs = nowMs
            )
        }
    }

    /**
     * Handles skipping (or fast-forwarding) from previousPhase to nextPhase.
     * Always leaves a DONE log for previousPhase (finalizing the current log if one exists,
     * or creating a 0ms skipped log if skipped from IDLE).
     * If autoStart is true, starts a new ACTIVE log for nextPhase.
     * Returns true to signal the completed session should be flushed to storage.
     */
    @Synchronized
    fun onSessionSkipped(
        previousPhase: TimerPhase,
        nextPhase: TimerPhase,
        autoStart: Boolean,
        wasCompleted: Boolean,
        nowMs: Long = System.currentTimeMillis(),
        date: String = LocalDate.now().toString()
    ): Boolean {
        val existingIdx = currentSessionId?.let { id -> _logs.indexOfFirst { it.id == id } } ?: -1
        if (existingIdx >= 0) {
            val existing = _logs[existingIdx]
            _logs[existingIdx] = existing.copy(
                status = SessionLogStatus.DONE,
                wasSkipped = !wasCompleted,
                updatedAtMs = nowMs
            )
            currentSessionId = null
        } else {
            val skippedLog = SessionLog(
                id = UUID.randomUUID().toString(),
                date = date,
                phase = previousPhase,
                durationMs = 0L,
                startedAtMs = nowMs,
                updatedAtMs = nowMs,
                status = SessionLogStatus.DONE,
                wasSkipped = true
            )
            _logs.add(0, skippedLog)
            trimToMax()
            currentRunLogIds.add(skippedLog.id)
        }

        if (autoStart) {
            createNewActiveLog(nextPhase, nowMs, date)
        }
        return true
    }

    /**
     * Handles resetting the current phase.
     * Finalizes and persists the log if time was accumulated; drops empty 0ms uncompleted logs.
     * Returns true if a non-empty log was finalized and should be flushed.
     */
    @Synchronized
    fun onSessionReset(nowMs: Long = System.currentTimeMillis()): Boolean {
        val id = currentSessionId ?: return false
        val existingIdx = _logs.indexOfFirst { it.id == id }
        currentSessionId = null
        if (existingIdx < 0) return false

        val existing = _logs[existingIdx]
        return if (existing.durationMs > 0L) {
            _logs[existingIdx] = existing.copy(
                status = SessionLogStatus.DONE,
                updatedAtMs = nowMs
            )
            true
        } else {
            _logs.removeAt(existingIdx)
            currentRunLogIds.remove(id)
            false
        }
    }

    @Synchronized
    fun updateLogDuration(
        logId: String,
        newDurationMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): SessionLogEditDelta? {
        val idx = _logs.indexOfFirst { it.id == logId }
        if (idx < 0) return null
        val old = _logs[idx]
        val clamped = newDurationMs.coerceAtLeast(0L)
        val delta = clamped - old.durationMs
        _logs[idx] = old.copy(
            durationMs = clamped,
            updatedAtMs = nowMs
        )
        return SessionLogEditDelta(
            logId = old.id,
            date = old.date,
            phase = old.phase,
            deltaMs = delta
        )
    }

    @Synchronized
    fun deleteLog(logId: String): SessionLogEditDelta? {
        val idx = _logs.indexOfFirst { it.id == logId }
        if (idx < 0) return null
        val old = _logs.removeAt(idx)
        if (currentSessionId == logId) {
            currentSessionId = null
        }
        return SessionLogEditDelta(
            logId = old.id,
            date = old.date,
            phase = old.phase,
            deltaMs = -old.durationMs
        )
    }

    private fun trimToMax() {
        while (_logs.size > maxLogs) {
            val removed = _logs.removeAt(_logs.lastIndex)
            currentRunLogIds.remove(removed.id)
        }
    }

    companion object {
        const val DEFAULT_MAX_LOGS = 500
    }
}
